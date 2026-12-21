package com.mourad.ebankbot.telegram;

import com.mourad.ebankbot.telegram.CreditDrafts.Draft;
import com.mourad.ebankbot.telegram.CreditTools.CreditRequest;
import com.mourad.ebankbot.telegram.CreditTools.LinkResult;
import com.mourad.ebankbot.telegram.CreditTools.RequestsResult;
import com.mourad.ebankbot.telegram.CreditTools.SubmitResult;
import com.mourad.ebankbot.telegram.TelegramApi.Button;
import com.mourad.ebankbot.telegram.TelegramApi.CallbackQuery;
import com.mourad.ebankbot.telegram.TelegramApi.Chat;
import com.mourad.ebankbot.telegram.TelegramApi.Message;
import com.mourad.ebankbot.telegram.TelegramApi.Update;
import com.mourad.ebankbot.telegram.TelegramApi.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TelegramBotTests {
    private static final long IMANE = 1;
    private static final long YASSINE = 2;

    private final TelegramApi telegram = mock();
    private final CreditTools creditTools = mock();
    private final TelegramAssistant assistant = mock();
    private final CreditDrafts drafts = new CreditDrafts(Duration.ofMinutes(15));
    private final TelegramBot bot = new TelegramBot(telegram, creditTools, drafts, assistant);

    @BeforeEach
    void clientsAreLinked() {
        when(creditTools.findCustomer(IMANE)).thenReturn("imane");
        when(creditTools.findCustomer(YASSINE)).thenReturn("yassine");
    }

    @Test
    void strangersNeverReachTheAssistant() {
        write(99, "50000 over 4 years");

        verify(telegram).sendMessage(99, TelegramBot.NOT_LINKED);
        verifyNoInteractions(assistant);
    }

    @Test
    void groupMessagesAreIgnored() {
        bot.handle(new Update(1, new Message(1, new User(IMANE, null), new Chat(-5, "group"), "hello"), null));

        verifyNoInteractions(telegram, assistant);
    }

    @Test
    void startLinkSendsTheCodeWithTheIdGivenByTelegram() {
        when(creditTools.link(99, "abc")).thenReturn(new LinkResult("imane", null));

        write(99, "/start abc");

        verify(telegram).sendMessage(eq(99L), contains("now linked"));
    }

    @Test
    void newLinkForgetsThePreviousClient() {
        Draft draft = prepareDraft(IMANE);
        when(creditTools.link(IMANE, "abc")).thenReturn(new LinkResult("yassine", null));

        write(IMANE, "/start abc");
        press(IMANE, "confirm:" + draft.id());

        verify(assistant).forget(IMANE);
        verify(creditTools, never()).submit(any());
    }

    @Test
    void statusListsTheRequestsWithoutTheAssistant() {
        Instant day = Instant.parse("2026-12-21T12:00:00Z");
        when(creditTools.findRequests(IMANE)).thenReturn(new RequestsResult(3, List.of(
                new CreditRequest("CR-1", new BigDecimal("50000"), 48, "TELEGRAM", "PENDING", day, null, null),
                new CreditRequest("CR-2", new BigDecimal("2000.5"), 12, "ANGULAR", "REFUSED", day, day, "Income too low")),
                null));

        write(IMANE, "/status");

        verify(telegram).sendMessage(IMANE, """
                Your 2 latest credit requests, out of 3. The others are in your E-Bank space.

                CR-1
                50,000.00 over 48 months, submitted on 21 Dec 2026 (Telegram)
                Status: pending

                CR-2
                2,000.50 over 12 months, submitted on 21 Dec 2026 (web)
                Status: refused on 21 Dec 2026
                Reason: Income too low""");
        verifyNoInteractions(assistant);
    }

    @Test
    void statusWithoutRequestsOrDuringAnOutage() {
        when(creditTools.findRequests(IMANE))
                .thenReturn(new RequestsResult(0, List.of(), null))
                .thenThrow(new IllegalStateException("down"));

        write(IMANE, "/status");
        write(IMANE, "/status");
        write(99, "/status");

        verify(telegram).sendMessage(IMANE, "You have no credit request yet.");
        verify(telegram).sendMessage(IMANE, TelegramBot.UNAVAILABLE);
        verify(telegram).sendMessage(99, TelegramBot.NOT_LINKED);
        verify(creditTools, never()).findRequests(99);
    }

    @Test
    void refusedLinkIsExplained() {
        when(creditTools.link(99, "abc")).thenReturn(new LinkResult(null, "This code is expired"));

        write(99, "/start abc");

        verify(telegram).sendMessage(99, "This code is expired");
    }

    @Test
    void summaryComesFromTheDraftAndSubmitsNothing() {
        prepareDraft(IMANE);

        ArgumentCaptor<String> text = ArgumentCaptor.captor();
        verify(telegram).sendMessage(eq(IMANE), text.capture(), any(Button.class), any(Button.class));
        assertThat(text.getValue()).contains("50,000.00").contains("48 months").doesNotContain("model says");
        verify(creditTools, never()).submit(any());
    }

    @Test
    void answerWithoutANewDraftIsPassedOn() {
        Draft draft = prepareDraft(IMANE);
        when(assistant.chat(IMANE, "yes")).thenReturn("Please press the button");

        write(IMANE, "yes");

        verify(telegram).sendMessage(IMANE, "Please press the button");
        verify(creditTools, never()).submit(any());
        assertThat(drafts.current(IMANE)).isEqualTo(draft);
    }

    @Test
    void confirmingSubmitsOnceAndGivesTheReference() {
        Draft draft = prepareDraft(IMANE);
        when(creditTools.submit(draft)).thenReturn(new SubmitResult("CR-2026-AAAAAAAA", null));

        press(IMANE, "confirm:" + draft.id());
        press(IMANE, "confirm:" + draft.id());

        verify(creditTools, times(1)).submit(draft);
        verify(telegram).sendMessage(eq(IMANE), contains("CR-2026-AAAAAAAA"));
        verify(telegram).sendMessage(eq(IMANE), contains("no longer valid"));
    }

    @Test
    void cancellingSubmitsNothing() {
        Draft first = prepareDraft(IMANE);
        press(IMANE, "cancel:" + first.id());
        press(IMANE, "confirm:" + first.id());

        Draft second = prepareDraft(IMANE);
        write(IMANE, "/cancel");
        press(IMANE, "confirm:" + second.id());

        verify(creditTools, never()).submit(any());
    }

    @Test
    void anotherUserCannotConfirm() {
        Draft draft = prepareDraft(IMANE);

        press(YASSINE, "confirm:" + draft.id());

        verify(creditTools, never()).submit(any());
        assertThat(drafts.current(IMANE)).isEqualTo(draft);
    }

    @Test
    void changedValuesInvalidateTheOldSummary() {
        Draft old = prepareDraft(IMANE);
        Draft current = prepareDraft(IMANE);
        when(creditTools.submit(current)).thenReturn(new SubmitResult("CR-1", null));

        press(IMANE, "confirm:" + old.id());
        verify(creditTools, never()).submit(any());
        press(IMANE, "confirm:" + current.id());
        verify(creditTools).submit(current);
    }

    @Test
    void outageKeepsTheDraftForAnotherTry() {
        Draft draft = prepareDraft(IMANE);
        when(creditTools.submit(draft))
                .thenThrow(new IllegalStateException("down"))
                .thenReturn(new SubmitResult("CR-1", null));

        press(IMANE, "confirm:" + draft.id());
        verify(telegram).sendMessage(eq(IMANE), contains("did not answer"), any(Button.class), any(Button.class));

        press(IMANE, "confirm:" + draft.id());
        verify(telegram).sendMessage(eq(IMANE), contains("CR-1"));
    }

    @Test
    void outageBeforeTheConversationIsExplained() {
        when(creditTools.findCustomer(IMANE)).thenThrow(new IllegalStateException("down"));

        write(IMANE, "hello");

        verify(telegram).sendMessage(IMANE, TelegramBot.UNAVAILABLE);
        verify(assistant, never()).chat(anyLong(), anyString());
    }

    @Test
    void expiredDraftCannotBeConfirmed() {
        CreditDrafts shortLived = new CreditDrafts(Duration.ZERO);
        Draft draft = shortLived.create(IMANE, new BigDecimal("50000"), 48);

        assertThat(shortLived.take(IMANE, draft.id())).isNull();
    }

    /** As when the model calls its tool while answering. */
    private Draft prepareDraft(long user) {
        when(assistant.chat(user, "50000 over 4 years")).thenAnswer(call -> {
            drafts.create(user, new BigDecimal("50000"), 48);
            return "The model says it is submitted!";
        });
        write(user, "50000 over 4 years");
        return drafts.current(user);
    }

    private void write(long user, String text) {
        bot.handle(new Update(1, new Message(1, new User(user, null), new Chat(user, "private"), text), null));
    }

    private void press(long user, String data) {
        bot.handle(new Update(1, null, new CallbackQuery("q", new User(user, null),
                new Message(1, null, new Chat(user, "private"), null), data)));
    }
}
