package com.mourad.ebankbot.telegram;

import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.ai.mcp.McpToolFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class McpToolsConfig {

    /**
     * Hides the credit-service tools from every language model. They identify the client by
     * a Telegram id given as a parameter: a model could be talked into using someone else's.
     */
    @Bean
    McpToolFilter mcpToolFilter() {
        return (connection, tool) -> !isCreditConnection(connection.clientInfo());
    }

    /** Spring AI names each client "&lt;application> - &lt;connection>". */
    static boolean isCreditConnection(McpSchema.Implementation client) {
        return client.name().endsWith(" - credit");
    }
}
