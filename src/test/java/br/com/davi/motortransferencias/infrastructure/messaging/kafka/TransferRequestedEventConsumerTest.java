
package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.domain.transfer.service.TransferSettlementService;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferRequestedEventConsumerTest {

    private static final UUID EVENT_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final String EVENT_TYPE = "TRANSFER_REQUESTED";
    private static final String AGGREGATE_ID = "100";

    @Mock
    private TransferSettlementService transferSettlementService;

    @InjectMocks
    private TransferRequestedEventConsumer consumer;

    @Test
    void shouldSettleTransferWhenEventIsValid() {
        TransferRequestedEvent event = validEvent();

        consumer.consume(event);

        verify(transferSettlementService).settle(
                100L,
                EVENT_ID,
                EVENT_TYPE
        );
    }

    @Test
    void shouldThrowExceptionWhenEventIsNull() {
        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(null)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenEventIdIsNull() {
        TransferRequestedEvent event = new TransferRequestedEvent(
                null,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                validPayload(),
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenAggregateIdIsInvalid() {
        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                "abc",
                EVENT_TYPE,
                validPayload(),
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenEventTypeIsInvalid() {
        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                "INVALID_EVENT",
                validPayload(),
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldPropagateSettlementFailure() {
        TransferRequestedEvent event = validEvent();

        doThrow(new RuntimeException("Database unavailable"))
                .when(transferSettlementService)
                .settle(100L, EVENT_ID, EVENT_TYPE);

        assertThrows(
                RuntimeException.class,
                () -> consumer.consume(event)
        );

        verify(transferSettlementService).settle(
                100L,
                EVENT_ID,
                EVENT_TYPE
        );
    }

    @Test
    void shouldThrowExceptionWhenAggregateTypeIsInvalid() {
        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "ACCOUNT",
                AGGREGATE_ID,
                EVENT_TYPE,
                validPayload(),
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenPayloadIsNull() {
        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                null,
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenSourceAccountIdIsNull() {
        TransferRequestedEvent.Payload payload =
                new TransferRequestedEvent.Payload(
                        null,
                        2L,
                        new BigDecimal("100.00")
                );

        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                payload,
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenDestinationAccountIdIsNull() {
        TransferRequestedEvent.Payload payload =
                new TransferRequestedEvent.Payload(
                        1L,
                        null,
                        new BigDecimal("100.00")
                );

        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                payload,
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenAmountIsNull() {
        TransferRequestedEvent.Payload payload =
                new TransferRequestedEvent.Payload(
                        1L,
                        2L,
                        null
                );

        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                payload,
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenAmountIsZero() {
        TransferRequestedEvent.Payload payload =
                new TransferRequestedEvent.Payload(
                        1L,
                        2L,
                        BigDecimal.ZERO
                );

        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                payload,
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenAmountIsNegative() {
        TransferRequestedEvent.Payload payload =
                new TransferRequestedEvent.Payload(
                        1L,
                        2L,
                        new BigDecimal("-10.00")
                );

        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                payload,
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    @Test
    void shouldThrowExceptionWhenSourceAccountIdIsZero() {
        assertInvalidEvent(new TransferRequestedEvent.Payload(
                0L, 2L, new BigDecimal("100.00")
        ));
    }

    @Test
    void shouldThrowExceptionWhenSourceAccountIdIsNegative() {
        assertInvalidEvent(new TransferRequestedEvent.Payload(
                -1L, 2L, new BigDecimal("100.00")
        ));
    }

    @Test
    void shouldThrowExceptionWhenDestinationAccountIdIsZero() {
        assertInvalidEvent(new TransferRequestedEvent.Payload(
                1L, 0L, new BigDecimal("100.00")
        ));
    }

    @Test
    void shouldThrowExceptionWhenDestinationAccountIdIsNegative() {
        assertInvalidEvent(new TransferRequestedEvent.Payload(
                1L, -2L, new BigDecimal("100.00")
        ));
    }

    @Test
    void shouldThrowExceptionWhenSourceAndDestinationAccountsAreEqual() {
        assertInvalidEvent(new TransferRequestedEvent.Payload(
                1L, 1L, new BigDecimal("100.00")
        ));
    }

    @Test
    void shouldThrowExceptionWhenAggregateIdIsBlank() {
        assertInvalidEvent("", "TRANSFER", EVENT_TYPE, validPayload());
    }

    @Test
    void shouldThrowExceptionWhenAggregateIdIsZero() {
        assertInvalidEvent("0", "TRANSFER", EVENT_TYPE, validPayload());
    }

    @Test
    void shouldThrowExceptionWhenAggregateIdIsNegative() {
        assertInvalidEvent("-100", "TRANSFER", EVENT_TYPE, validPayload());
    }

    @Test
    void shouldThrowExceptionWhenAggregateTypeIsNull() {
        assertInvalidEvent(AGGREGATE_ID, null, EVENT_TYPE, validPayload());
    }

    @Test
    void shouldThrowExceptionWhenEventTypeIsNull() {
        assertInvalidEvent(AGGREGATE_ID, "TRANSFER", null, validPayload());
    }

    private void assertInvalidEvent(TransferRequestedEvent.Payload payload) {
        assertInvalidEvent(AGGREGATE_ID, "TRANSFER", EVENT_TYPE, payload);
    }

    private void assertInvalidEvent(
            String aggregateId,
            String aggregateType,
            String eventType,
            TransferRequestedEvent.Payload payload
    ) {
        TransferRequestedEvent event = new TransferRequestedEvent(
                EVENT_ID,
                aggregateType,
                aggregateId,
                eventType,
                payload,
                OffsetDateTime.now()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> consumer.consume(event)
        );

        verifyNoInteractions(transferSettlementService);
    }

    private TransferRequestedEvent validEvent() {
        return new TransferRequestedEvent(
                EVENT_ID,
                "TRANSFER",
                AGGREGATE_ID,
                EVENT_TYPE,
                validPayload(),
                OffsetDateTime.now()
        );
    }

    private TransferRequestedEvent.Payload validPayload() {
        return new TransferRequestedEvent.Payload(
                1L,
                2L,
                new BigDecimal("100.00")
        );
    }
}
