package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.config.OutboxPublisherProperties;
import br.com.davi.motortransferencias.infrastructure.messaging.OutboxEventPublisher;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.TimeUnit;

@Component
public class KafkaOutboxEventPublisher implements OutboxEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final OutboxPublisherProperties properties;

    public KafkaOutboxEventPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            OutboxPublisherProperties properties
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public void publish(TransferRequestedEvent event) {
        try {
            String message = objectMapper.writeValueAsString(event);

            kafkaTemplate
                    .send(
                            properties.topic(),
                            event.aggregateId(),
                            message
                    )
                    .get(properties.sendTimeoutSeconds(), TimeUnit.SECONDS);

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Publicação interrompida para o evento: " + event.eventId(),
                    exception
            );

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Falha ao publicar evento no Kafka: " + event.eventId(),
                    exception
            );
        }
    }
}