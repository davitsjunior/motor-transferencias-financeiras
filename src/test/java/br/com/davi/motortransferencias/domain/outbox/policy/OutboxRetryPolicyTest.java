
package br.com.davi.motortransferencias.domain.outbox.policy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

class OutboxRetryPolicyTest {

    private OutboxRetryPolicy retryPolicy;

    @BeforeEach
    void setUp() {
        retryPolicy = new OutboxRetryPolicy();
    }

    @Test
    void shouldCalculateExponentialBackoff() {
        assertDelay(1, 10);
        assertDelay(2, 20);
        assertDelay(3, 40);
        assertDelay(4, 80);
        assertDelay(5, 160);
    }

    @Test
    void shouldRespectMaximumDelay() {
        assertDelay(6, 300);
        assertDelay(7, 300);
        assertDelay(10, 300);
    }

    @Test
    void shouldThrowExceptionWhenAttemptIsZero() {
        assertThrows(
                IllegalArgumentException.class,
                () -> retryPolicy.calculateNextAttemptAt(0)
        );
    }

    @Test
    void shouldThrowExceptionWhenAttemptIsNegative() {
        assertThrows(
                IllegalArgumentException.class,
                () -> retryPolicy.calculateNextAttemptAt(-1)
        );
    }

    private void assertDelay(int attempt, long expectedSeconds) {
        OffsetDateTime before = OffsetDateTime.now();

        OffsetDateTime nextAttemptAt =
                retryPolicy.calculateNextAttemptAt(attempt);

        OffsetDateTime after = OffsetDateTime.now();

        OffsetDateTime expectedMinimum =
                before.plusSeconds(expectedSeconds);

        OffsetDateTime expectedMaximum =
                after.plusSeconds(expectedSeconds);

        assertFalse(nextAttemptAt.isBefore(expectedMinimum));
        assertFalse(nextAttemptAt.isAfter(expectedMaximum));
    }
}
