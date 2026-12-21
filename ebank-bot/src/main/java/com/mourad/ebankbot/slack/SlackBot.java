package com.mourad.ebankbot.slack;

import com.mourad.ebankbot.agents.EbankAIAgent;
import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.jakarta_socket_mode.SocketModeApp;
import com.slack.api.model.event.AppMentionEvent;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
@ConditionalOnExpression("!'${slack.app-token:}'.isBlank() && !'${slack.bot-token:}'.isBlank()")
public class SlackBot {

    private final EbankAIAgent ebankAIAgent;
    private final String appToken;
    private final String botToken;
    private final Set<String> allowedUserIds;

    private SocketModeApp socketModeApp;
    private ExecutorService workers;

    public SlackBot(EbankAIAgent ebankAIAgent,
                    @Value("${slack.app-token}") String appToken,
                    @Value("${slack.bot-token}") String botToken,
                    @Value("${slack.allowed-user-ids:}") Set<String> allowedUserIds) {
        this.ebankAIAgent = ebankAIAgent;
        this.appToken = appToken;
        this.botToken = botToken;
        this.allowedUserIds = allowedUserIds;
    }

    @PostConstruct
    public void start() throws Exception {
        workers = Executors.newFixedThreadPool(4);

        App app = new App(AppConfig.builder().singleTeamBotToken(botToken).build());

        app.event(AppMentionEvent.class, (payload, ctx) -> {
            AppMentionEvent event = payload.getEvent();

            // Strip the leading "<@U123ABC>" mention so the model gets only the question
            String query = event.getText().replaceAll("<@[^>]+>", "").trim();

            // The model call takes longer than Slack's 3s ack deadline, so answer on
            // another thread and acknowledge immediately. Otherwise Slack assumes the
            // delivery failed and redelivers the event up to 3 times.
            workers.submit(() -> {
                try {
                    String answer = !allowedUserIds.contains(event.getUser())
                            ? "You are not allowed to use this assistant. Your Slack id is " + event.getUser() + "."
                            : query.isEmpty()
                            ? "Ask me something about customers, accounts or transactions."
                            : ebankAIAgent.chat(query, event.getUser());
                    ctx.say(answer);
                } catch (Exception e) {
                    ctx.logger.error("Failed to answer Slack mention from {}", event.getUser(), e);
                }
            });

            return ctx.ack();
        });

        socketModeApp = new SocketModeApp(appToken, app);
        socketModeApp.startAsync();
    }

    @PreDestroy
    public void stop() throws Exception {
        if (socketModeApp != null) {
            socketModeApp.stop();
        }
        if (workers != null) {
            workers.shutdown();
        }
    }
}
