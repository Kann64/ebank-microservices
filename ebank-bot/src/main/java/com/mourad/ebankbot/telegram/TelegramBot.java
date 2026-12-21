package com.mourad.ebankbot.telegram;

import com.mourad.ebankbot.telegram.CreditDrafts.Draft;
import com.mourad.ebankbot.telegram.TelegramApi.Button;
import com.mourad.ebankbot.telegram.TelegramApi.CallbackQuery;
import com.mourad.ebankbot.telegram.TelegramApi.Message;
import com.mourad.ebankbot.telegram.TelegramApi.Update;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Decides what to do with each Telegram update. Who the client is always comes from the update. */
@Component
@TelegramEnabled
class TelegramBot {
    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);

    static final String NOT_LINKED = """
            Your Telegram account is not linked to E-Bank yet.
            Log in to your E-Bank space, open "Telegram" and follow the link shown there.""";
    static final String WELCOME = """
            Hello %s! I can help you request a credit. Tell me the amount and the duration, \
            for example: 50000 over 4 years.
            Nothing is submitted until you press Confirm. Send /cancel to give up.
            To follow your requests, ask me or send /status.""";
    static final String UNAVAILABLE =
            "The credit service is unavailable at the moment. Please try again in a few minutes.";

    private final TelegramApi telegram;
    private final CreditTools creditTools;
    private final CreditDrafts drafts;
    private final TelegramAssistant assistant;

    TelegramBot(TelegramApi telegram, CreditTools creditTools, CreditDrafts drafts, TelegramAssistant assistant) {
        this.telegram = telegram;
        this.creditTools = creditTools;
        this.drafts = drafts;
        this.assistant = assistant;
    }

    void handle(Update update) {
        if (update.callbackQuery() != null) {
            onButton(update.callbackQuery());
        } else if (update.message() != null && update.message().text() != null && update.message().from() != null
                // In a group, everybody would see the client's requests
                && "private".equals(update.message().chat().type())) {
            onMessage(update.message());
        }
    }

    private void onMessage(Message message) {
        long userId = message.from().id();
        long chatId = message.chat().id();
        String text = message.text().trim();

        if (text.startsWith("/start ")) {
            link(userId, chatId, text.substring("/start ".length()).trim());
            return;
        }
        if (text.equals("/cancel")) {
            drafts.discard(userId);
            assistant.forget(userId);
            telegram.sendMessage(chatId, "Cancelled. Nothing was submitted.");
            return;
        }

        String customer;
        try {
            customer = creditTools.findCustomer(userId);
        } catch (RuntimeException e) {
            log.error("Could not look up Telegram user {}", userId, e);
            telegram.sendMessage(chatId, UNAVAILABLE);
            return;
        }
        if (customer == null) {
            telegram.sendMessage(chatId, NOT_LINKED);
        } else if (text.equals("/status")) {
            sendRequests(userId, chatId);
        } else if (text.startsWith("/")) {
            telegram.sendMessage(chatId, WELCOME.formatted(customer));
        } else {
            converse(userId, chatId, text);
        }
    }

    private void sendRequests(long userId, long chatId) {
        String requests;
        try {
            requests = CreditTexts.requests(creditTools.findRequests(userId));
        } catch (RuntimeException e) {
            log.error("Could not list the requests of Telegram user {}", userId, e);
            requests = UNAVAILABLE;
        }
        telegram.sendMessage(chatId, requests);
    }

    private void link(long userId, long chatId, String code) {
        try {
            CreditTools.LinkResult result = creditTools.link(userId, code);
            if (result.error() == null) {
                // The account may have been linked to another client before
                drafts.discard(userId);
                assistant.forget(userId);
            }
            telegram.sendMessage(chatId, result.error() != null
                    ? result.error()
                    : "Your Telegram account is now linked. " + WELCOME.formatted(result.customerName()));
        } catch (RuntimeException e) {
            log.error("Could not link Telegram user {}", userId, e);
            telegram.sendMessage(chatId, UNAVAILABLE);
        }
    }

    private void converse(long userId, long chatId, String text) {
        Draft before = drafts.current(userId);
        String answer;
        try {
            answer = assistant.chat(userId, text);
        } catch (RuntimeException e) {
            log.error("The assistant could not answer Telegram user {}", userId, e);
            telegram.sendMessage(chatId, "I could not process your message. Nothing was submitted. Please try again.");
            return;
        }
        Draft draft = drafts.current(userId);
        if (draft != null && draft != before) {
            // The client confirms what the code recorded, not what the model says it understood
            sendSummary(chatId, draft, "Please check your credit request:");
        } else {
            telegram.sendMessage(chatId, answer == null || answer.isBlank() ? "Could you rephrase that?" : answer);
        }
    }

    private void onButton(CallbackQuery query) {
        long userId = query.from().id();
        String[] action = String.valueOf(query.data()).split(":", 2);

        telegram.answerCallbackQuery(query.id());
        if (query.message() != null) {
            removeButtons(query.message());
        }
        Draft draft = action.length == 2 ? drafts.take(userId, action[1]) : null;
        // In a private chat, the chat id is the user id
        if (draft == null) {
            telegram.sendMessage(userId, "This summary is no longer valid: it was already used, replaced or has expired. "
                    + "You can see your submitted requests in your E-Bank space.");
        } else if (action[0].equals("confirm")) {
            submit(userId, draft);
        } else {
            assistant.forget(userId);
            telegram.sendMessage(userId, "Cancelled. Nothing was submitted.");
        }
    }

    private void submit(long userId, Draft draft) {
        CreditTools.SubmitResult result;
        try {
            result = creditTools.submit(draft);
        } catch (RuntimeException e) {
            log.error("Could not submit draft {} of Telegram user {}", draft.id(), userId, e);
            drafts.restore(draft);
            sendSummary(userId, draft, "The credit service did not answer. You can press Confirm again: "
                    + "your request will not be submitted twice.");
            return;
        }
        assistant.forget(userId);
        telegram.sendMessage(userId, result.error() != null
                ? "Your request was not submitted. " + result.error()
                : "Your credit request has been submitted.\nReference: " + result.reference()
                + "\nAn adviser will review it. Send /status to follow it, or see your E-Bank space.");
    }

    private void sendSummary(long chatId, Draft draft, String introduction) {
        telegram.sendMessage(chatId, "%s%n%nAmount: %s%nDuration: %d months".formatted(
                        introduction, CreditTexts.amount(draft.amount()), draft.durationMonths()),
                new Button("Confirm", "confirm:" + draft.id()),
                new Button("Cancel", "cancel:" + draft.id()));
    }

    private void removeButtons(Message message) {
        try {
            telegram.removeButtons(message.chat().id(), message.messageId());
        } catch (RuntimeException e) {
            // Cosmetic: a used draft is refused anyway
            log.debug("Could not remove the buttons", e);
        }
    }
}
