package com.mourad.ebankbot.telegram;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The few methods of the Telegram Bot API that the bot needs: https://core.telegram.org/bots/api */
@Component
@TelegramEnabled
class TelegramApi {
    private static final int POLL_SECONDS = 25;
    private static final int MAX_MESSAGE_LENGTH = 4096;

    private final RestClient client;
    private final String token;

    TelegramApi(@Value("${telegram.bot-token}") String token,
                @Value("${telegram.api-url:https://api.telegram.org}") String apiUrl) {
        this.token = token;
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory();
        // Longer than a poll that brings nothing
        requests.setReadTimeout(Duration.ofSeconds(POLL_SECONDS + 15));
        this.client = RestClient.builder()
                .baseUrl(apiUrl + "/bot" + token)
                .requestFactory(requests)
                .build();
    }

    record User(long id, String username) {
    }

    record Chat(long id, String type) {
    }

    record Message(@JsonProperty("message_id") long messageId, User from, Chat chat, String text) {
    }

    record CallbackQuery(String id, User from, Message message, String data) {
    }

    record Update(@JsonProperty("update_id") long updateId, Message message,
                  @JsonProperty("callback_query") CallbackQuery callbackQuery) {
    }

    record Button(String text, @JsonProperty("callback_data") String callbackData) {
    }

    private record Response<T>(T result) {
    }

    /** Waits until something happens, or returns an empty list after a while. */
    List<Update> getUpdates(long offset) {
        return call("getUpdates", Map.of("offset", offset, "timeout", POLL_SECONDS,
                "allowed_updates", List.of("message", "callback_query")), new ParameterizedTypeReference<>() {
        });
    }

    User getMe() {
        return call("getMe", Map.of(), new ParameterizedTypeReference<>() {
        });
    }

    void sendMessage(long chatId, String text, Button... buttons) {
        Map<String, Object> body = new HashMap<>();
        body.put("chat_id", chatId);
        body.put("text", text.length() <= MAX_MESSAGE_LENGTH ? text : text.substring(0, MAX_MESSAGE_LENGTH));
        if (buttons.length > 0) {
            body.put("reply_markup", Map.of("inline_keyboard", List.of(List.of(buttons))));
        }
        call("sendMessage", body, new ParameterizedTypeReference<Response<Object>>() {
        });
    }

    /** Stops the loading animation of the pressed button. */
    void answerCallbackQuery(String id) {
        call("answerCallbackQuery", Map.of("callback_query_id", id), new ParameterizedTypeReference<Response<Object>>() {
        });
    }

    void removeButtons(long chatId, long messageId) {
        call("editMessageReplyMarkup", Map.of("chat_id", chatId, "message_id", messageId),
                new ParameterizedTypeReference<Response<Object>>() {
                });
    }

    private <T> T call(String method, Map<String, Object> body, ParameterizedTypeReference<Response<T>> type) {
        try {
            Response<T> response = client.post().uri("/" + method).body(body).retrieve().body(type);
            return response == null ? null : response.result();
        } catch (RestClientException e) {
            // The token is part of the URL, which these exceptions quote: keep it, and the cause, out of the logs
            throw new TelegramException(method + " failed: " + String.valueOf(e.getMessage()).replace(token, "***"));
        }
    }

    static class TelegramException extends RuntimeException {
        TelegramException(String message) {
            super(message);
        }
    }
}
