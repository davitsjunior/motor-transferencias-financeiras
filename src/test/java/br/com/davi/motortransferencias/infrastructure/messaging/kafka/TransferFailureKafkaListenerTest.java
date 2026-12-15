
package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.domain.messaging.service.OrphanEventService;
import br.com.davi.motortransferencias.domain.transfer.exception.TransferNotFoundException;
import br.com.davi.motortransferencias.domain.transfer.service.TransferFailureService;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferFailureKafkaListenerTest {

    private static final UUID EVENT_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final String JSON_MESSAGE = """
            {
              "eventId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
              "aggregateType": "TRANSFER",
              "aggregateId": "100",
              "eventType": "TRANSFER_REQUESTED",
              "payload": {
                "sourceAccountId": 1,
                "destinationAccountId": 2,
                "amount": 100.00
              },
              "createdAt": "2026-12-07T17:00:00-03:00"
            }
            """;

    private static final String EVENT_JSON = "{\"eventId\":\"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa\"}";

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private TransferFailureService transferFailureService;

    @Mock
    private OrphanEventService orphanEventService;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private TransferFailureKafkaListener listener;

    private TransferRequestedEvent createEvent() {
        return new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                "100",
                "TRANSFER_REQUESTED",
                new TransferRequestedEvent.Payload(
                        1L,
                        2L,
                        new BigDecimal("100.00")
                ),
                OffsetDateTime.parse("2026-12-07T17:00:00-03:00")
        );
    }

    @Test
    void shouldProcessMessageAndAcknowledgeAfterSuccessfulFailureHandling()
            throws Exception {

        TransferRequestedEvent event = createEvent();

        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenReturn(event);

        listener.onMessage(JSON_MESSAGE, acknowledgment);

        InOrder inOrder = inOrder(transferFailureService, acknowledgment);

        inOrder.verify(transferFailureService)
                .failPermanently(100L, EVENT_ID);

        inOrder.verify(acknowledgment).acknowledge();

        verifyNoInteractions(orphanEventService);
    }

    @Test
    void shouldRegisterOrphanEventAndAcknowledgeWhenTransferDoesNotExist()
            throws Exception {

        TransferRequestedEvent event = createEvent();

        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenReturn(event);

        doThrow(new TransferNotFoundException(100L))
                .when(transferFailureService)
                .failPermanently(100L, EVENT_ID);

        when(objectMapper.writeValueAsString(event))
                .thenReturn(EVENT_JSON);

        listener.onMessage(JSON_MESSAGE, acknowledgment);

        InOrder inOrder = inOrder(
                transferFailureService,
                orphanEventService,
                acknowledgment
        );

        inOrder.verify(transferFailureService)
                .failPermanently(100L, EVENT_ID);

        inOrder.verify(orphanEventService).register(
                EVENT_ID,
                "TRANSFER",
                "100",
                "TRANSFER_REQUESTED",
                EVENT_JSON,
                "Transfer not found: 100"
        );

        inOrder.verify(acknowledgment).acknowledge();
    }

    @Test
    void shouldNotAcknowledgeWhenOrphanRegistrationFails()
            throws Exception {

        TransferRequestedEvent event = createEvent();

        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenReturn(event);

        doThrow(new TransferNotFoundException(100L))
                .when(transferFailureService)
                .failPermanently(100L, EVENT_ID);

        when(objectMapper.writeValueAsString(event))
                .thenReturn(EVENT_JSON);

        doThrow(new RuntimeException("Database unavailable"))
                .when(orphanEventService)
                .register(
                        EVENT_ID,
                        "TRANSFER",
                        "100",
                        "TRANSFER_REQUESTED",
                        EVENT_JSON,
                        "Transfer not found: 100"
                );

        assertThrows(
                RuntimeException.class,
                () -> listener.onMessage(JSON_MESSAGE, acknowledgment)
        );

        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void shouldNotAcknowledgeWhenDeserializationFails()
            throws Exception {

        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenThrow(new RuntimeException("Invalid JSON"));

        assertThrows(
                RuntimeException.class,
                () -> listener.onMessage(JSON_MESSAGE, acknowledgment)
        );

        verifyNoInteractions(
                transferFailureService,
                orphanEventService
        );

        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void shouldNotAcknowledgeWhenEventHasInvalidAggregateId()
            throws Exception {

        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                "abc",
                "TRANSFER_REQUESTED",
                new TransferRequestedEvent.Payload(
                        1L,
                        2L,
                        new BigDecimal("100.00")
                ),
                OffsetDateTime.now()
        );

        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenReturn(event);

        assertThrows(
                IllegalArgumentException.class,
                () -> listener.onMessage(JSON_MESSAGE, acknowledgment)
        );

        verifyNoInteractions(
                transferFailureService,
                orphanEventService
        );

        verify(acknowledgment, never()).acknowledge();
    }
}
