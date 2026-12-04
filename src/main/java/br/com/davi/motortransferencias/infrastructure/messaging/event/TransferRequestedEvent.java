package br.com.davi.motortransferencias.infrastructure.messaging.event;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TransferRequestedEvent(
        UUID eventId,
        String aggregateType,
        String aggregateId,
        String eventType,
        Payload payload,
        OffsetDateTime createdAt
) {

    public record Payload(
            Long sourceAccountId,
            Long destinationAccountId,
            BigDecimal amount
    ) {
    }
}