package com.mourad.ebankbot;

import com.mourad.ebankbot.agents.EbankAIAgent;
import com.mourad.ebankbot.discord.DiscordAutoConfigurationFilter;
import com.mourad.ebankbot.discord.DiscordBot;
import com.mourad.ebankbot.slack.SlackBot;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Answers;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Discord and Slack need no token to start the application, and only answer the listed users. */
class ChannelAccessTests {
    private static final String DISCORD_CLASS = "com.zgamelogic.discord.components.DiscordBot";

    private final EbankAIAgent agent = mock();
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            // As SpringApplication does: this is what splits the comma-separated lists
            .withInitializer(c -> c.getBeanFactory().setConversionService(new ApplicationConversionService()))
            .withBean(EbankAIAgent.class, () -> agent);

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "''     | 1 | false",
            "'1, 2' | 1 | true",
            "'1, 2' | 2 | true",
            "'1, 2' | 3 | false",
            "'12'   | 1 | false"})
    void discordOnlyAnswersListedUsers(String allowed, String author, boolean answered) {
        when(agent.chat("hello", author)).thenReturn("answer");
        MessageReceivedEvent event = mock(Answers.RETURNS_DEEP_STUBS);
        when(event.getAuthor().getId()).thenReturn(author);
        when(event.getMessage().getContentRaw()).thenReturn("hello");

        context.withUserConfiguration(DiscordBot.class)
                .withPropertyValues("discord.allowed-user-ids=" + allowed)
                .run(started -> started.getBean(DiscordBot.class).perform(event));

        if (answered) {
            verify(event.getChannel()).sendMessage("answer");
        } else {
            verify(agent, never()).chat(anyString(), anyString());
            verify(event.getChannel()).sendMessage("You are not allowed to use this assistant. Your Discord id is "
                    + author + ".");
        }
    }

    @ParameterizedTest
    @CsvSource({"'', false", "some-token, true"})
    void discordLibraryIsOnlyLoadedWithAToken(String token, boolean loaded) {
        DiscordAutoConfigurationFilter filter = new DiscordAutoConfigurationFilter();
        filter.setEnvironment(new MockEnvironment().withProperty("discord.token", token));

        assertThat(filter.match(new String[]{DISCORD_CLASS, "org.example.Other", null}, null))
                .containsExactly(loaded, true, true);
    }

    @Test
    void slackIsNotStartedWithoutBothTokens() {
        context.withUserConfiguration(SlackBot.class)
                .withPropertyValues("slack.app-token=", "slack.bot-token=some-token")
                .run(started -> assertThat(started).hasNotFailed().doesNotHaveBean(SlackBot.class));
    }
}
