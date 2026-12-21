package com.mourad.ebankbot.telegram;

import com.mourad.ebankbot.telegram.TelegramApi.Update;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

/**
 * Fetches the updates by long polling: the bot calls Telegram, so it works from a laptop
 * without any public address.
 */
@Component
@TelegramEnabled
class TelegramPoller implements SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(TelegramPoller.class);
    private static final int WORKERS = 4;

    private final TelegramApi telegram;
    private final TelegramBot bot;

    private volatile boolean running;
    private Thread poller;
    private List<ExecutorService> workers;

    TelegramPoller(TelegramApi telegram, TelegramBot bot) {
        this.telegram = telegram;
        this.bot = bot;
    }

    @Override
    public void start() {
        workers = IntStream.range(0, WORKERS).mapToObj(i -> Executors.newSingleThreadExecutor()).toList();
        running = true;
        poller = Thread.ofPlatform().name("telegram-poller").start(this::poll);
    }

    private void poll() {
        long offset = 0;
        while (running) {
            try {
                for (Update update : telegram.getUpdates(offset)) {
                    offset = update.updateId() + 1;
                    dispatch(update);
                }
            } catch (RuntimeException e) {
                if (running) {
                    log.warn("Telegram is not reachable, trying again in 3 seconds. {}", e.getMessage());
                    pause();
                }
            }
        }
    }

    /** One worker per user: messages of a client stay in order, and a slow answer does not block the others. */
    private void dispatch(Update update) {
        long userId = update.callbackQuery() != null ? update.callbackQuery().from().id()
                : update.message() != null && update.message().from() != null ? update.message().from().id() : 0;
        workers.get((int) (userId % WORKERS)).submit(() -> {
            try {
                bot.handle(update);
            } catch (RuntimeException e) {
                log.error("Could not handle Telegram update {}", update.updateId(), e);
            }
        });
    }

    private void pause() {
        try {
            TimeUnit.SECONDS.sleep(3);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }

    @Override
    public void stop() {
        running = false;
        poller.interrupt();
        workers.forEach(ExecutorService::shutdown);
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
