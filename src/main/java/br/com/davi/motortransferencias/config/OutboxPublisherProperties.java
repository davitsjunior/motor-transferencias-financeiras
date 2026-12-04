
package br.com.davi.motortransferencias.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.outbox.publisher")
public record OutboxPublisherProperties(
        String topic,
        int batchSize,
        long lockDurationSeconds,
        int maxAttempts,
        long sendTimeoutSeconds
) {
}
