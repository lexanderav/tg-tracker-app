package com.example.tracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.telegram")
public record TelegramProperties(
        String botToken,
        String miniAppUrl,
        boolean allowMockInitData
) {
    public boolean hasBotToken() {
        return botToken != null && !botToken.isBlank();
    }
}
