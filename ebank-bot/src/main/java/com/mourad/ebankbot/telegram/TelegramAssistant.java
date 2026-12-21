package com.mourad.ebankbot.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Talks with a client about credit requests. Unlike EbankAIAgent it cannot read any bank
 * data except this client's own requests, and it can prepare a request but not submit it.
 */
@Component
@TelegramEnabled
class TelegramAssistant {
    private static final Logger log = LoggerFactory.getLogger(TelegramAssistant.class);
    private static final String TELEGRAM_USER_ID = "telegramUserId";

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final CreditDrafts drafts;
    private final CreditTools creditTools;

    TelegramAssistant(ChatClient.Builder chatClient, ChatMemory chatMemory, CreditDrafts drafts,
                      CreditTools creditTools) {
        this.chatMemory = chatMemory;
        this.drafts = drafts;
        this.creditTools = creditTools;
        this.chatClient = chatClient
                .defaultSystem("""
                        You help a bank client request a credit and follow their requests on Telegram. Answer in the client's language, \
                        in short plain text without Markdown.
                        For a new request you need two values: the amount and the duration in months (convert years to months). \
                        Ask for what is missing and never guess a value.
                        As soon as you have both, call prepareCreditRequest. The client then sees a summary \
                        with a Confirm button. Call it again if they change a value.
                        You cannot submit a request, and only that button can. Never say that a request was \
                        submitted, never invent a reference, and if the client writes "yes" or "confirm", \
                        tell them to press the button.
                        For questions about existing requests, always call listMyCreditRequests, even if you \
                        called it before: a status can change. Only repeat what it returns, and never predict a \
                        decision. You cannot change or cancel a submitted request.
                        You cannot see accounts: for those, send them to their E-Bank space. \
                        Politely decline anything unrelated to credit requests.""")
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultTools(this)
                .build();
    }

    String chat(long telegramUserId, String text) {
        return chatClient.prompt()
                .user(text)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId(telegramUserId)))
                // Known from Telegram's update and hidden from the model
                .toolContext(Map.of(TELEGRAM_USER_ID, telegramUserId))
                .call()
                .content();
    }

    void forget(long telegramUserId) {
        chatMemory.clear(conversationId(telegramUserId));
    }

    @Tool(description = "Prepare a credit request and show its summary to the client for confirmation. Submits nothing.")
    String prepareCreditRequest(@ToolParam(description = "Amount of the credit") BigDecimal amount,
                                @ToolParam(description = "Duration in months") Integer durationMonths,
                                ToolContext context) {
        String error = creditTools.check(amount, durationMonths);
        if (error != null) {
            return "Not possible, ask the client for other values: " + error;
        }
        drafts.create((Long) context.getContext().get(TELEGRAM_USER_ID), amount, durationMonths);
        return "The summary is shown to the client, who now has to press Confirm. Nothing is submitted yet.";
    }

    @Tool(description = "List the latest credit requests of the client you are talking to, with their status "
            + "and the reason of the decision")
    String listMyCreditRequests(ToolContext context) {
        long telegramUserId = (Long) context.getContext().get(TELEGRAM_USER_ID);
        try {
            return CreditTexts.requests(creditTools.findRequests(telegramUserId));
        } catch (RuntimeException e) {
            log.error("Could not list the requests of Telegram user {}", telegramUserId, e);
            return "The credit service is unavailable. Ask the client to try again in a few minutes.";
        }
    }

    private static String conversationId(long telegramUserId) {
        return "telegram-" + telegramUserId;
    }
}
