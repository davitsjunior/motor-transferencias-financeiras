
package br.com.davi.motortransferencias.domain.outbox.entity;

import br.com.davi.motortransferencias.domain.outbox.OutboxEventStatus;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

class OutboxEventTest {

    private OutboxEvent createEvent() {
        return new OutboxEvent(
                "TRANSFER",
                "123",
                "TRANSFER_REQUESTED",
                """
                {
                    "transferId": 123,
                    "amount": 500.00
                }
                """
        );
    }

    @Test
    void shouldCreateEventWithPendingStatus() {
        OutboxEvent event = createEvent();

        assertNotNull(event.getEventId());
        Assertions.assertEquals(OutboxEventStatus.PENDING, event.getStatus());
        assertEquals(0, event.getAttempts());
        assertNotNull(event.getCreatedAt());
        assertNotNull(event.getNextAttemptAt());
        assertNull(event.getLockedUntil());
        assertNull(event.getPublishedAt());
    }

    @Test
    void shouldMarkPendingEventAsProcessing() {
        OutboxEvent event = createEvent();

        event.markAsProcessing(OffsetDateTime.now().plusMinutes(5));

        assertEquals(OutboxEventStatus.PROCESSING, event.getStatus());
        assertNotNull(event.getLockedUntil());
    }

    @Test
    void shouldMarkProcessingEventAsPublished() {
        OutboxEvent event = createEvent();
        event.markAsProcessing(OffsetDateTime.now().plusMinutes(5));

        event.markAsPublished();

        assertEquals(OutboxEventStatus.PUBLISHED, event.getStatus());
        assertNotNull(event.getPublishedAt());
        assertNull(event.getLockedUntil());
        assertNull(event.getLastError());
    }

    @Test
    void shouldReturnToPendingWhenFailureOccurs() {
        OutboxEvent event = createEvent();
        event.markAsProcessing(OffsetDateTime.now().plusMinutes(5));

        OffsetDateTime nextAttempt = OffsetDateTime.now().plusMinutes(2);

        event.registerFailure(
                "Kafka unavailable",
                3,
                nextAttempt
        );

        assertEquals(OutboxEventStatus.PENDING, event.getStatus());
        assertEquals(1, event.getAttempts());
        assertEquals("Kafka unavailable", event.getLastError());
        assertEquals(nextAttempt, event.getNextAttemptAt());
        assertNull(event.getLockedUntil());
    }

    @Test
    void shouldMarkEventAsDeadWhenMaximumAttemptsIsReached() {
        OutboxEvent event = createEvent();

        for (int attempt = 0; attempt < 3; attempt++) {
            event.markAsProcessing(OffsetDateTime.now().plusMinutes(5));

            event.registerFailure(
                    "Publication failed",
                    3,
                    OffsetDateTime.now().plusMinutes(2)
            );
        }

        assertEquals(OutboxEventStatus.DEAD, event.getStatus());
        assertEquals(3, event.getAttempts());
        assertNull(event.getLockedUntil());
        assertNull(event.getPublishedAt());
    }

    @Test
    void shouldNotProcessEventThatIsNotPending() {
        OutboxEvent event = createEvent();
        event.markAsProcessing(OffsetDateTime.now().plusMinutes(5));

        assertThrows(
                IllegalStateException.class,
                () -> event.markAsProcessing(
                        OffsetDateTime.now().plusMinutes(5)
                )
        );
    }

    @Test
    void shouldNotPublishEventThatIsNotProcessing() {
        OutboxEvent event = createEvent();

        assertThrows(
                IllegalStateException.class,
                event::markAsPublished
        );
    }

    @Test
    void shouldNotRegisterFailureWhenEventIsNotProcessing() {
        OutboxEvent event = createEvent();

        assertThrows(
                IllegalStateException.class,
                () -> event.registerFailure(
                        "Error",
                        3,
                        OffsetDateTime.now().plusMinutes(2)
                )
        );
    }
}
