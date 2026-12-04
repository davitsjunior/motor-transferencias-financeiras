
package br.com.davi.motortransferencias.domain.outbox.service;

import br.com.davi.motortransferencias.domain.outbox.OutboxEventStatus;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import br.com.davi.motortransferencias.domain.outbox.policy.OutboxRetryPolicy;
import br.com.davi.motortransferencias.domain.outbox.repository.OutboxEventRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxEventServiceTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private OutboxRetryPolicy retryPolicy;

    @InjectMocks
    private OutboxEventService outboxEventService;

    @Test
    void shouldClaimPendingEventsSuccessfully() {

        OutboxEvent event1 = new OutboxEvent(
                "TRANSFER",
                "101",
                "TRANSFER_REQUESTED",
                "{\"transferId\":101}"
        );

        OutboxEvent event2 = new OutboxEvent(
                "TRANSFER",
                "102",
                "TRANSFER_REQUESTED",
                "{\"transferId\":102}"
        );

        when(outboxEventRepository.findEventsToProcess(
                any(OffsetDateTime.class),
                eq(10)
        )).thenReturn(List.of(event1, event2));

        List<OutboxEvent> claimedEvents =
                outboxEventService.claimPendingEvents(10, 60);

        assertEquals(2, claimedEvents.size());

        Assertions.assertEquals(OutboxEventStatus.PROCESSING,
                claimedEvents.get(0).getStatus());

        assertEquals(OutboxEventStatus.PROCESSING,
                claimedEvents.get(1).getStatus());

        assertTrue(claimedEvents.get(0).getLockedUntil()
                .isAfter(OffsetDateTime.now()));

        assertTrue(claimedEvents.get(1).getLockedUntil()
                .isAfter(OffsetDateTime.now()));

        verify(outboxEventRepository).findEventsToProcess(
                any(OffsetDateTime.class),
                eq(10)
        );
    }

    @Test
    void shouldReturnEmptyListWhenThereAreNoPendingEvents() {

        when(outboxEventRepository.findEventsToProcess(
                any(OffsetDateTime.class),
                eq(10)
        )).thenReturn(List.of());

        List<OutboxEvent> claimedEvents =
                outboxEventService.claimPendingEvents(10, 60);

        assertTrue(claimedEvents.isEmpty());
    }

    @Test
    void shouldThrowExceptionWhenBatchSizeIsZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> outboxEventService.claimPendingEvents(0, 60)
        );
    }

    @Test
    void shouldThrowExceptionWhenLockDurationIsZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> outboxEventService.claimPendingEvents(10, 0)
        );
    }


    @Test
    void shouldRegisterFailureAndScheduleNextAttempt() {

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "401",
                "TRANSFER_REQUESTED",
                "{\"transferId\":401}"
        );

        OffsetDateTime lockedUntil = OffsetDateTime.now().plusMinutes(1);
        event.markAsProcessing(lockedUntil);

        UUID eventId = event.getEventId();
        OffsetDateTime nextAttemptAt = OffsetDateTime.now().plusSeconds(20);

        when(outboxEventRepository.findByEventIdForUpdate(eventId))
                .thenReturn(Optional.of(event));

        when(retryPolicy.calculateNextAttemptAt(1))
                .thenReturn(nextAttemptAt);

        outboxEventService.registerFailure(
                eventId,
                "Kafka unavailable",
                3
        );

        assertEquals(1, event.getAttempts());
        assertEquals("Kafka unavailable", event.getLastError());
        assertEquals(OutboxEventStatus.PENDING, event.getStatus());
        assertNull(event.getLockedUntil());
        assertEquals(nextAttemptAt, event.getNextAttemptAt());

        verify(retryPolicy).calculateNextAttemptAt(1);
    }


    @Test
    void shouldMarkEventAsDeadWhenMaxAttemptsIsReached() {

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "402",
                "TRANSFER_REQUESTED",
                "{\"transferId\":402}"
        );

        event.markAsProcessing(OffsetDateTime.now().plusMinutes(1));

        UUID eventId = event.getEventId();

        when(outboxEventRepository.findByEventIdForUpdate(eventId))
                .thenReturn(Optional.of(event));

        outboxEventService.registerFailure(
                eventId,
                "Kafka unavailable",
                1
        );

        assertEquals(1, event.getAttempts());
        assertEquals(OutboxEventStatus.DEAD, event.getStatus());
        assertEquals("Kafka unavailable", event.getLastError());
        assertNull(event.getLockedUntil());

        verify(retryPolicy, never()).calculateNextAttemptAt(anyInt());
    }


    @Test
    void shouldThrowExceptionWhenEventDoesNotExist() {

        UUID eventId = UUID.randomUUID();

        when(outboxEventRepository.findByEventIdForUpdate(eventId))
                .thenReturn(Optional.empty());

        assertThrows(
                EntityNotFoundException.class,
                () -> outboxEventService.registerFailure(
                        eventId,
                        "Kafka unavailable",
                        3
                )
        );

        verify(retryPolicy, never()).calculateNextAttemptAt(anyInt());
    }

    @Test
    void shouldRegisterPublishedEventSuccessfully() {

        UUID eventId = UUID.randomUUID();

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "301",
                "TRANSFER_REQUESTED",
                "{\"transferId\":301}"
        );

        event.markAsProcessing(
                OffsetDateTime.now().plusSeconds(60)
        );

        when(outboxEventRepository.findByEventIdForUpdate(eventId))
                .thenReturn(Optional.of(event));

        outboxEventService.registerPublished(eventId);

        assertEquals(
                OutboxEventStatus.PUBLISHED,
                event.getStatus()
        );

        assertNotNull(event.getPublishedAt());
        assertNull(event.getLockedUntil());

        verify(outboxEventRepository)
                .findByEventIdForUpdate(eventId);
    }

}
