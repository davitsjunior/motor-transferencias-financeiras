package br.com.davi.motortransferencias.infrastructure.messaging.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TransferRequestedEventMapperTest {

    private TransferRequestedEventMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new TransferRequestedEventMapper(new ObjectMapper());
    }

    @Test
    void shouldConvertOutboxEventToTransferRequestedEvent() {

        String payload = """
                {
                    "sourceAccountId": 10,
                    "destinationAccountId": 20,
                    "amount": 150.00
                }
                """;

        OutboxEvent outboxEvent = new OutboxEvent(
                "TRANSFER",
                "123",
                "TRANSFER_REQUESTED",
                payload
        );


        TransferRequestedEvent result = mapper.toEvent(outboxEvent);

        assertNotNull(result);
        assertEquals(outboxEvent.getEventId(), result.eventId());
        assertEquals("TRANSFER", result.aggregateType());
        assertEquals("123", result.aggregateId());
        assertEquals("TRANSFER_REQUESTED", result.eventType());

        assertEquals(10L, result.payload().sourceAccountId());
        assertEquals(20L, result.payload().destinationAccountId());
        assertEquals(
                0,
                new BigDecimal("150.00").compareTo(result.payload().amount())
        );

        assertEquals(outboxEvent.getCreatedAt(), result.createdAt());
    }

    @Test
    void shouldThrowExceptionWhenPayloadIsInvalid() {

        OutboxEvent outboxEvent = new OutboxEvent(
                "TRANSFER",
                "123",
                "TRANSFER_REQUESTED",
                "{ json inválido"
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> mapper.toEvent(outboxEvent)
        );
    }
}