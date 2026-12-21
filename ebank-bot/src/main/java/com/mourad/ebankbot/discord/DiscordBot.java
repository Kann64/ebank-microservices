package com.mourad.ebankbot.discord;

import com.mourad.ebankbot.agents.EbankAIAgent;
import com.zgamelogic.discord.annotations.DiscordController;
import com.zgamelogic.discord.annotations.DiscordMapping;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;

import java.util.Set;

@DiscordController
public class DiscordBot {

    private static final Logger log = LoggerFactory.getLogger(DiscordBot.class);

    private final EbankAIAgent ebankAIAgent;
    private final Set<String> allowedUserIds;

    public DiscordBot(EbankAIAgent ebankAIAgent,
                      @Value("${discord.allowed-user-ids:}") Set<String> allowedUserIds) {
        this.ebankAIAgent = ebankAIAgent;
        this.allowedUserIds = allowedUserIds;
    }

    @DiscordMapping
    public void perform(MessageReceivedEvent event) {
        if (event.getAuthor().isBot()) {
            return;
        }

        String query = event.getMessage().getContentRaw();
        log.info("Discord message from {} in #{}: [{}]",
                event.getAuthor().getId(),
                event.getChannel().getName(),
                query);

        if (query.isBlank()) {
            log.warn("Message content was empty. MESSAGE_CONTENT is requested in "
                    + "application.properties, so check the Message Content Intent "
                    + "toggle in the Discord Developer Portal.");
            return;
        }

        if (!allowedUserIds.contains(event.getAuthor().getId())) {
            event.getChannel().sendMessage("You are not allowed to use this assistant. Your Discord id is "
                    + event.getAuthor().getId() + ".").queue();
            return;
        }

        try {
            String response = ebankAIAgent.chat(query, event.getAuthor().getId());
            log.info("Answering with {} characters", response == null ? 0 : response.length());
            event.getChannel().sendMessage(response).queue();
        } catch (Exception e) {
            log.error("Failed to answer Discord message [{}]", query, e);
            event.getChannel().sendMessage("Sorry, something went wrong: " + e.getMessage()).queue();
        }
    }
}
