package br.com.davi.motortransferencias.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaRetryProperties(
        Retry retry,
        Dlt dlt
) {
    public record Retry(
            long intervalMs,
            long maxAttempts
    ) {}

    public record Dlt(
            String topic,
            String groupId,
            String invalidTopic,
            long intervalMs,
            long maxAttempts
    ) {}
}