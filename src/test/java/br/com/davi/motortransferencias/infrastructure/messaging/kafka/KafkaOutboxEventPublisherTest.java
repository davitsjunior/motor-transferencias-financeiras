
package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.config.OutboxPublisherProperties;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KafkaOutboxEventPublisherTest {

    private KafkaTemplate<String, String> kafkaTemplate;
    private ObjectMapper objectMapper;
    private OutboxPublisherProperties properties;
    private KafkaOutboxEventPublisher publisher;

    @BeforeEach
    void setUp() {
        kafkaTemplate = mock(KafkaTemplate.class);
        objectMapper = new ObjectMapper();

        properties = new OutboxPublisherProperties(
                "transfer.requested",
                10,
                60,
                5,
                10
        );

        publisher = new KafkaOutboxEventPublisher(
                kafkaTemplate,
                objectMapper,
                properties
        );
    }

    @Test
    void shouldPublishEventToConfiguredTopic() {
        TransferRequestedEvent event = createEvent();

        CompletableFuture<SendResult<String, String>> future =
                CompletableFuture.completedFuture(null);

        when(kafkaTemplate.send(
                anyString(),
                anyString(),
                anyString()
        )).thenReturn(future);

        assertDoesNotThrow(() -> publisher.publish(event));

        verify(kafkaTemplate).send(
                eq("transfer.requested"),
                eq("123"),
                anyString()
        );
    }

    @Test
    void shouldUseAggregateIdAsKafkaMessageKey() {
        TransferRequestedEvent event = createEvent();

        when(kafkaTemplate.send(
                anyString(),
                anyString(),
                anyString()
        )).thenReturn(CompletableFuture.completedFuture(null));

        publisher.publish(event);

        verify(kafkaTemplate).send(
                eq("transfer.requested"),
                eq(event.aggregateId()),
                anyString()
        );
    }

    @Test
    void shouldThrowExceptionWhenKafkaPublicationFails() {
        TransferRequestedEvent event = createEvent();

        CompletableFuture<SendResult<String, String>> future =
                CompletableFuture.failedFuture(
                        new RuntimeException("Kafka indisponível")
                );

        when(kafkaTemplate.send(
                anyString(),
                anyString(),
                anyString()
        )).thenReturn(future);

        assertThrows(
                IllegalStateException.class,
                () -> publisher.publish(event)
        );
    }


    @Test
    void shouldThrowExceptionWhenKafkaAcknowledgmentTimesOut() throws Exception {
        TransferRequestedEvent event = createEvent();

        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, String>> future =
                mock(CompletableFuture.class);

        when(kafkaTemplate.send(
                anyString(),
                anyString(),
                anyString()
        )).thenReturn(future);

        when(future.get(10L, TimeUnit.SECONDS))
                .thenThrow(new TimeoutException("Tempo de espera esgotado"));

        assertThrows(
                IllegalStateException.class,
                () -> publisher.publish(event)
        );

        verify(future).get(10L, TimeUnit.SECONDS);
    }


    private TransferRequestedEvent createEvent() {
        return new TransferRequestedEvent(
                UUID.randomUUID(),
                "TRANSFER",
                "123",
                "TRANSFER_REQUESTED",
                new TransferRequestedEvent.Payload(
                        10L,
                        20L,
                        new BigDecimal("150.00")
                ),
                OffsetDateTime.now()
        );
    }

    @Test
    void shouldRestoreInterruptStatusWhenPublicationIsInterrupted()
            throws Exception {

        TransferRequestedEvent event = createEvent();

        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<String, String>> future =
                mock(CompletableFuture.class);

        when(kafkaTemplate.send(
                anyString(),
                anyString(),
                anyString()
        )).thenReturn(future);

        when(future.get(10L, TimeUnit.SECONDS))
                .thenThrow(new InterruptedException("Publicação interrompida"));

        try {
            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    () -> publisher.publish(event)
            );

            assertTrue(exception.getMessage().contains(event.eventId().toString()));
            assertTrue(Thread.currentThread().isInterrupted());

        } finally {
            Thread.interrupted();
        }
    }
}
