package br.com.davi.motortransferencias.infrastructure.messaging.event;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;

@Component
public class TransferRequestedEventMapper {

    private final ObjectMapper objectMapper;

    public TransferRequestedEventMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public TransferRequestedEvent toEvent(OutboxEvent outboxEvent) {
        try {
            JsonNode payload = objectMapper.readTree(outboxEvent.getPayload());

            TransferRequestedEvent.Payload transferPayload =
                    objectMapper.treeToValue(
                            payload,
                            TransferRequestedEvent.Payload.class
                    );

            return new TransferRequestedEvent(
                    outboxEvent.getEventId(),
                    outboxEvent.getAggregateType(),
                    outboxEvent.getAggregateId(),
                    outboxEvent.getEventType(),
                    transferPayload,
                    outboxEvent.getCreatedAt()
            );

        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "Não foi possível converter o evento do Outbox",
                    exception
            );
        }
    }
}