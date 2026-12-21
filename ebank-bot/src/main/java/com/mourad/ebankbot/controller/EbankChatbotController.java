package com.mourad.ebankbot.controller;

import com.mourad.ebankbot.agents.EbankAIAgent;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
public class EbankChatbotController {
    private final EbankAIAgent ebankAIAgent;

    public EbankChatbotController(EbankAIAgent ebankAIAgent) {
        this.ebankAIAgent = ebankAIAgent;
    }

    @GetMapping(value = "/chat", produces = MediaType.TEXT_PLAIN_VALUE)
    public String chat(@RequestParam String query, @RequestParam(defaultValue = "1") String conversationId,
                       @AuthenticationPrincipal Jwt jwt) {
        return ebankAIAgent.chat(query, ownConversation(jwt, conversationId));
    }

    @GetMapping(value = "/chatStream", produces = MediaType.TEXT_PLAIN_VALUE)
    public Flux<String> chatStream(@RequestParam String query, @RequestParam(defaultValue = "1") String conversationId,
                                   @AuthenticationPrincipal Jwt jwt) {
        return ebankAIAgent.chatStream(query, ownConversation(jwt, conversationId));
    }

    /** The id chosen by the browser is only unique for its user: never mix two advisers' conversations. */
    private static String ownConversation(Jwt jwt, String conversationId) {
        return jwt.getSubject() + ":" + conversationId;
    }
}
