
package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.domain.messaging.service.OrphanEventService;
import br.com.davi.motortransferencias.domain.transfer.exception.TransferNotFoundException;
import br.com.davi.motortransferencias.domain.transfer.service.TransferSettlementService;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

@Component
public class TransferRequestedEventConsumer {

    private static final String EXPECTED_EVENT_TYPE = "TRANSFER_REQUESTED";
    private static final String EXPECTED_AGGREGATE_TYPE = "TRANSFER";

    private final TransferSettlementService transferSettlementService;
    private final OrphanEventService orphanEventService;
    private final ObjectMapper objectMapper;

    public TransferRequestedEventConsumer(
            OrphanEventService orphanEventService, ObjectMapper objectMapper, TransferSettlementService transferSettlementService
    ) {
        this.orphanEventService = orphanEventService;
        this.objectMapper = objectMapper;
        this.transferSettlementService = transferSettlementService;
    }

    public void consume(TransferRequestedEvent event) {

        if (event == null) {
            throw new IllegalArgumentException("Evento não pode ser nulo");
        }

        if (event.eventId() == null) {
            throw new IllegalArgumentException("Event ID não pode ser nulo");
        }

        if (event.payload() == null) {
            throw new IllegalArgumentException("Payload do evento não pode ser nulo");
        }

        if (event.payload().sourceAccountId() == null
                || event.payload().sourceAccountId() <= 0) {
            throw new IllegalArgumentException(
                    "ID da conta de origem deve ser positivo"
            );
        }

        if (event.payload().destinationAccountId() == null
                || event.payload().destinationAccountId() <= 0) {
            throw new IllegalArgumentException(
                    "ID da conta de destino deve ser positivo"
            );
        }

        if (event.payload().sourceAccountId()
                .equals(event.payload().destinationAccountId())) {
            throw new IllegalArgumentException(
                    "Conta de origem e destino devem ser diferentes"
            );
        }

        if (event.payload().amount() == null
                || event.payload().amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Valor da transferência deve ser maior que zero"
            );
        }

        if (!EXPECTED_AGGREGATE_TYPE.equals(event.aggregateType())) {
            throw new IllegalArgumentException("Tipo de agregado inválido");
        }

        if (!EXPECTED_EVENT_TYPE.equals(event.eventType())) {
            throw new IllegalArgumentException("Tipo de evento inválido");
        }

        if (event.aggregateId() == null || event.aggregateId().isBlank()) {
            throw new IllegalArgumentException("Aggregate ID não pode ser nulo ou vazio");
        }

        final Long transferId;

        try {
            transferId = Long.valueOf(event.aggregateId());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Aggregate ID inválido", exception);
        }

        if (transferId <= 0) {
            throw new IllegalArgumentException("Aggregate ID deve ser positivo");
        }

        try {
            transferSettlementService.settle(
                    transferId,
                    event.eventId(),
                    event.eventType()
            );

        } catch (TransferNotFoundException exception) {

            String eventJson = objectMapper.writeValueAsString(event);

            orphanEventService.register(
                    event.eventId(),
                    event.aggregateType(),
                    event.aggregateId(),
                    event.eventType(),
                    eventJson,
                    exception.getMessage()
            );
        }
    }
}
