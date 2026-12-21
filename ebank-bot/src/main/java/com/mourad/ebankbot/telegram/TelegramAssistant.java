package com.mourad.ebankbot.telegram;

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
 * Talks with a client to find out the amount and duration. Unlike EbankAIAgent it cannot
 * read any bank data: its only tool prepares a draft, which submits nothing.
 */
@Component
@TelegramEnabled
class TelegramAssistant {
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
                        You help a bank client request a credit on Telegram. Answer in the client's language, \
                        in short plain text without Markdown.
                        You need two values: the amount and the duration in months (convert years to months). \
                        Ask for what is missing and never guess a value.
                        As soon as you have both, call prepareCreditRequest. The client then sees a summary \
                        with a Confirm button. Call it again if they change a value.
                        You cannot submit a request, and only that button can. Never say that a request was \
                        submitted, never invent a reference, and if the client writes "yes" or "confirm", \
                        tell them to press the button.
                        You cannot see accounts or existing requests: for those, send them to their E-Bank space. \
                        Politely decline anything unrelated to a credit request.""")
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

    private static String conversationId(long telegramUserId) {
        return "telegram-" + telegramUserId;
    }
}
