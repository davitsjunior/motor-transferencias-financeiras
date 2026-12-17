package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.domain.messaging.service.OrphanEventService;
import br.com.davi.motortransferencias.domain.transfer.exception.TransferNotFoundException;
import br.com.davi.motortransferencias.domain.transfer.service.TransferFailureService;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class TransferFailureKafkaListener {

    private final ObjectMapper objectMapper;
    private final TransferFailureService transferFailureService;
    private final OrphanEventService orphanEventService;

    public TransferFailureKafkaListener(
            ObjectMapper objectMapper,
            TransferFailureService transferFailureService, OrphanEventService orphanEventService
    ) {
        this.objectMapper = objectMapper;
        this.transferFailureService = transferFailureService;
        this.orphanEventService = orphanEventService;
    }

    @KafkaListener(
            id = "transferFailureListener",
            topics = "${app.kafka.dlt.topic}",
            groupId = "${app.kafka.dlt.group-id}",
            containerFactory = "dltKafkaListenerContainerFactory"
    )

    public void onMessage(
            String message,
            Acknowledgment acknowledgment
    ) throws Exception {

        TransferRequestedEvent event = objectMapper.readValue(
                message,
                TransferRequestedEvent.class
        );

        if (event.eventId() == null
                || event.aggregateId() == null
                || event.aggregateId().isBlank()) {
            throw new IllegalArgumentException(
                    "DLT event must contain eventId and aggregateId"
            );
        }

        Long transferId;

        try {
            transferId = Long.valueOf(event.aggregateId());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "Invalid transfer ID in DLT event",
                    exception
            );
        }

        try {
            transferFailureService.failPermanently(
                    transferId,
                    event.eventId()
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

        acknowledgment.acknowledge();
    }
}