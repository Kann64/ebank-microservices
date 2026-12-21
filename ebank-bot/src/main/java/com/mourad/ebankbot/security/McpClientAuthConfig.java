package com.mourad.ebankbot.security;

import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

/**
 * Signs every MCP call with the bot's own Keycloak token. Without it customer-service
 * and ebank-service answer 401. The manager caches the token and renews it on expiry.
 */
@Configuration
public class McpClientAuthConfig {

    @Bean
    McpSyncHttpClientRequestCustomizer mcpBearerToken(ClientRegistrationRepository registrations,
                                                      OAuth2AuthorizedClientService clients) {
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
        var request = OAuth2AuthorizeRequest.withClientRegistrationId("keycloak").principal("ebank-bot").build();

        return (builder, method, endpoint, body, context) -> {
            var client = manager.authorize(request);
            if (client == null) {
                throw new IllegalStateException("Keycloak gave the bot no access token");
            }
            builder.setHeader("Authorization", "Bearer " + client.getAccessToken().getTokenValue());
        };
    }
}
