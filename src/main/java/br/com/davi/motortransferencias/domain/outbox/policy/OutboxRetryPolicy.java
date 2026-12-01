
package br.com.davi.motortransferencias.domain.outbox.policy;

import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

@Component
public class OutboxRetryPolicy {

    private static final long INITIAL_DELAY_SECONDS = 10;
    private static final long MAX_DELAY_SECONDS = 300;

    public OffsetDateTime calculateNextAttemptAt(int attempt) {
        if (attempt <= 0) {
            throw new IllegalArgumentException(
                    "Attempt must be positive"
            );
        }

        long delay = INITIAL_DELAY_SECONDS;

        for (int i = 1; i < attempt; i++) {
            if (delay >= MAX_DELAY_SECONDS / 2) {
                delay = MAX_DELAY_SECONDS;
                break;
            }

            delay *= 2;
        }

        delay = Math.min(delay, MAX_DELAY_SECONDS);

        return OffsetDateTime.now().plusSeconds(delay);
    }
}
