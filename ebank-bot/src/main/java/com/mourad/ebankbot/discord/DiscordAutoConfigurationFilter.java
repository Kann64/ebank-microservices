package com.mourad.ebankbot.discord;

import org.springframework.boot.autoconfigure.AutoConfigurationImportFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationMetadata;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Leaves the Discord starter out when no token is configured. It has no option for that
 * and would stop the whole application. Registered in META-INF/spring.factories.
 */
public class DiscordAutoConfigurationFilter implements AutoConfigurationImportFilter, EnvironmentAware {
    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public boolean[] match(String[] classNames, AutoConfigurationMetadata metadata) {
        boolean enabled = StringUtils.hasText(environment.getProperty("discord.token"));
        boolean[] keep = new boolean[classNames.length];
        for (int i = 0; i < classNames.length; i++) {
            keep[i] = enabled || classNames[i] == null || !classNames[i].startsWith("com.zgamelogic.discord.");
        }
        return keep;
    }
}
