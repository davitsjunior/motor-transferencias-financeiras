package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class TransferRequestedKafkaListener {

    private final ObjectMapper objectMapper;
    private final TransferRequestedEventConsumer eventConsumer;

    public TransferRequestedKafkaListener(
            ObjectMapper objectMapper,
            TransferRequestedEventConsumer eventConsumer
    ) {
        this.objectMapper = objectMapper;
        this.eventConsumer = eventConsumer;
    }

    @KafkaListener(
            id = "transferRequestedListener",
            topics = "${app.outbox.publisher.topic}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void onMessage(
            String message,
            Acknowledgment acknowledgment
    ) throws Exception {

        TransferRequestedEvent event = objectMapper.readValue(
                message,
                TransferRequestedEvent.class
        );

        eventConsumer.consume(event);

        acknowledgment.acknowledge();
    }
}
