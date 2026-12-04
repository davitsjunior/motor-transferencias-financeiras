
package br.com.davi.motortransferencias.infrastructure.messaging.service;

import br.com.davi.motortransferencias.config.OutboxPublisherProperties;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import br.com.davi.motortransferencias.domain.outbox.service.OutboxEventService;
import br.com.davi.motortransferencias.infrastructure.messaging.OutboxEventPublisher;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEventMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxPublisherServiceTest {

    private OutboxEventService outboxEventService;
    private TransferRequestedEventMapper eventMapper;
    private OutboxEventPublisher eventPublisher;
    private OutboxPublisherService publisherService;

    @BeforeEach
    void setUp() {
        outboxEventService = mock(OutboxEventService.class);
        eventMapper = mock(TransferRequestedEventMapper.class);
        eventPublisher = mock(OutboxEventPublisher.class);

        OutboxPublisherProperties properties =
                new OutboxPublisherProperties(
                        "transfer.requested",
                        10,
                        60,
                        5,
                        10
                );

        publisherService = new OutboxPublisherService(
                outboxEventService,
                eventMapper,
                eventPublisher,
                properties
        );
    }

    @Test
    void shouldDoNothingWhenThereAreNoPendingEvents() {
        when(outboxEventService.claimPendingEvents(10, 60))
                .thenReturn(List.of());

        publisherService.publishPendingEvents();

        verifyNoInteractions(eventMapper, eventPublisher);
        verify(outboxEventService, never()).registerPublished(any());
        verify(outboxEventService, never()).registerFailure(
                any(),
                anyString(),
                anyInt()
        );
    }

    @Test
    void shouldPublishEventAndRegisterItAsPublished() {
        OutboxEvent event = createOutboxEvent();
        TransferRequestedEvent transferEvent = createTransferEvent();

        when(outboxEventService.claimPendingEvents(10, 60))
                .thenReturn(List.of(event));

        when(eventMapper.toEvent(event)).thenReturn(transferEvent);

        publisherService.publishPendingEvents();

        verify(eventPublisher).publish(transferEvent);
        verify(outboxEventService).registerPublished(event.getEventId());

        verify(outboxEventService, never()).registerFailure(
                any(),
                anyString(),
                anyInt()
        );
    }

    @Test
    void shouldRegisterFailureWhenKafkaPublicationFails() {
        OutboxEvent event = createOutboxEvent();
        TransferRequestedEvent transferEvent = createTransferEvent();

        when(outboxEventService.claimPendingEvents(10, 60))
                .thenReturn(List.of(event));

        when(eventMapper.toEvent(event)).thenReturn(transferEvent);

        doThrow(new IllegalStateException("Kafka indisponível"))
                .when(eventPublisher)
                .publish(transferEvent);

        publisherService.publishPendingEvents();

        verify(outboxEventService).registerFailure(
                eq(event.getEventId()),
                eq("Kafka indisponível"),
                eq(5)
        );

        verify(outboxEventService, never())
                .registerPublished(any());
    }

    @Test
    void shouldContinueProcessingOtherEventsWhenOneFails() {
        OutboxEvent firstEvent = createOutboxEvent();
        OutboxEvent secondEvent = createOutboxEvent();

        TransferRequestedEvent firstTransfer = createTransferEvent();
        TransferRequestedEvent secondTransfer = createTransferEvent();

        when(outboxEventService.claimPendingEvents(10, 60))
                .thenReturn(List.of(firstEvent, secondEvent));

        when(eventMapper.toEvent(firstEvent)).thenReturn(firstTransfer);
        when(eventMapper.toEvent(secondEvent)).thenReturn(secondTransfer);

        doThrow(new IllegalStateException("Kafka indisponível"))
                .when(eventPublisher)
                .publish(firstTransfer);

        publisherService.publishPendingEvents();

        verify(outboxEventService).registerFailure(
                eq(firstEvent.getEventId()),
                eq("Kafka indisponível"),
                eq(5)
        );

        verify(eventPublisher).publish(secondTransfer);

        verify(outboxEventService)
                .registerPublished(secondEvent.getEventId());
    }

    private OutboxEvent createOutboxEvent() {
        return new OutboxEvent(
                "TRANSFER",
                UUID.randomUUID().toString(),
                "TRANSFER_REQUESTED",
                """
                {
                    "sourceAccountId": 10,
                    "destinationAccountId": 20,
                    "amount": 150.00
                }
                """
        );
    }

    private TransferRequestedEvent createTransferEvent() {
        return new TransferRequestedEvent(
                UUID.randomUUID(),
                "TRANSFER",
                "123",
                "TRANSFER_REQUESTED",
                new TransferRequestedEvent.Payload(
                        10L,
                        20L,
                        new BigDecimal("150.00")
                ),
                OffsetDateTime.now()
        );
    }


    @Test
    void shouldNotRegisterFailureWhenRegisterPublishedFails() {
        OutboxEvent event = createOutboxEvent();
        TransferRequestedEvent transferEvent = createTransferEvent();

        when(outboxEventService.claimPendingEvents(10, 60))
                .thenReturn(List.of(event));

        when(eventMapper.toEvent(event)).thenReturn(transferEvent);

        doThrow(new IllegalStateException("PostgreSQL indisponível"))
                .when(outboxEventService)
                .registerPublished(event.getEventId());

        assertThrows(
                IllegalStateException.class,
                () -> publisherService.publishPendingEvents()
        );

        verify(eventPublisher).publish(transferEvent);

        verify(outboxEventService).registerPublished(event.getEventId());

        verify(outboxEventService, never()).registerFailure(
                any(),
                anyString(),
                anyInt()
        );
    }

    @Test
    void shouldPropagateExceptionWhenFailureRegistrationFails() {
        OutboxEvent event = createOutboxEvent();
        TransferRequestedEvent transferEvent = createTransferEvent();

        when(outboxEventService.claimPendingEvents(10, 60))
                .thenReturn(List.of(event));

        when(eventMapper.toEvent(event)).thenReturn(transferEvent);

        doThrow(new IllegalStateException("Kafka indisponível"))
                .when(eventPublisher)
                .publish(transferEvent);

        doThrow(new IllegalStateException("PostgreSQL indisponível"))
                .when(outboxEventService)
                .registerFailure(
                        eq(event.getEventId()),
                        anyString(),
                        eq(5)
                );

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> publisherService.publishPendingEvents()
        );

        assertEquals(
                "PostgreSQL indisponível",
                exception.getMessage()
        );

        verify(outboxEventService, never())
                .registerPublished(any());
    }

}
