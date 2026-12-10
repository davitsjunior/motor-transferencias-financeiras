
package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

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
class TransferRequestedKafkaListenerTest {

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

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private TransferRequestedEventConsumer eventConsumer;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private TransferRequestedKafkaListener listener;

    @Test
    void shouldProcessMessageAndAcknowledgeAfterSuccessfulConsumption()
            throws Exception {

        TransferRequestedEvent event = new TransferRequestedEvent(
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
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

        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenReturn(event);

        listener.onMessage(JSON_MESSAGE, acknowledgment);

        InOrder inOrder = inOrder(eventConsumer, acknowledgment);

        inOrder.verify(eventConsumer).consume(event);
        inOrder.verify(acknowledgment).acknowledge();
    }

    @Test
    void shouldNotAcknowledgeWhenConsumptionFails() throws Exception {
        TransferRequestedEvent event = new TransferRequestedEvent(
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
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

        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenReturn(event);

        doThrow(new RuntimeException("Database unavailable"))
                .when(eventConsumer)
                .consume(event);

        assertThrows(
                RuntimeException.class,
                () -> listener.onMessage(JSON_MESSAGE, acknowledgment)
        );

        verify(eventConsumer).consume(event);
        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void shouldNotAcknowledgeWhenDeserializationFails() throws Exception {
        when(objectMapper.readValue(
                JSON_MESSAGE,
                TransferRequestedEvent.class
        )).thenThrow(new RuntimeException("Invalid JSON"));

        assertThrows(
                RuntimeException.class,
                () -> listener.onMessage(JSON_MESSAGE, acknowledgment)
        );

        verifyNoInteractions(eventConsumer);
        verify(acknowledgment, never()).acknowledge();
    }
}
