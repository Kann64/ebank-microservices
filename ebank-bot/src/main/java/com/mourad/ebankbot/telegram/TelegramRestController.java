package com.mourad.ebankbot.telegram;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lets Angular build the "open in Telegram" link without configuring the bot's name twice. */
@RestController
@TelegramEnabled
class TelegramRestController {
    private final TelegramApi telegram;
    private volatile String username;

    TelegramRestController(TelegramApi telegram) {
        this.telegram = telegram;
    }

    record BotInfo(String username) {
    }

    @GetMapping("/telegram")
    BotInfo bot() {
        if (username == null) {
            username = telegram.getMe().username();
        }
        return new BotInfo(username);
    }
}
