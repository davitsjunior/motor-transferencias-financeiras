package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.config.KafkaRetryProperties;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.PartitionInfo;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.kafka.support.ExceptionMatcher;
import org.springframework.util.backoff.BackOffExecution;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class KafkaErrorHandlerConfigurationTest {

    @Test
    void shouldConfigureThreeRetriesBeforeDeadLetter() {
        KafkaRetryProperties properties = new KafkaRetryProperties(
                new KafkaRetryProperties.Retry(2000L, 3L),
                new KafkaRetryProperties.Dlt(
                        "transfer.requested.dlt",
                        "transfer-failure-group",
                        "transfer.requested.dlt.invalid",
                        2000L,
                        3L
                )
        );

        KafkaErrorHandlerConfiguration configuration =
                new KafkaErrorHandlerConfiguration();

        BackOffExecution execution =
                configuration.kafkaRetryBackOff(properties).start();

        assertEquals(2000L, execution.nextBackOff());
        assertEquals(2000L, execution.nextBackOff());
        assertEquals(2000L, execution.nextBackOff());

        assertEquals(
                BackOffExecution.STOP,
                execution.nextBackOff()
        );
    }

    @Test
    void shouldConfigureDeadLetterPublishingRecoverer() {
        KafkaRetryProperties properties = new KafkaRetryProperties(
                new KafkaRetryProperties.Retry(2000L, 3L),
                new KafkaRetryProperties.Dlt(
                        "transfer.requested.dlt",
                        "transfer-failure-group",
                        "transfer.requested.dlt.invalid",
                        2000L,
                        3L
                )
        );

        KafkaErrorHandlerConfiguration configuration =
                new KafkaErrorHandlerConfiguration();

        KafkaTemplate<String, String> kafkaTemplate =
                mock(KafkaTemplate.class);

        var recoverer = configuration.deadLetterPublishingRecoverer(
                kafkaTemplate,
                properties
        );

        assertNotNull(recoverer);
    }

    @Test
    void shouldCreateErrorHandlerWithPermanentExceptions() {
        KafkaRetryProperties properties = new KafkaRetryProperties(
                new KafkaRetryProperties.Retry(2000L, 3L),
                new KafkaRetryProperties.Dlt(
                        "transfer.requested.dlt",
                        "transfer-failure-group",
                        "transfer.requested.dlt.invalid",
                        2000L,
                        3L
                )
        );

        KafkaErrorHandlerConfiguration configuration =
                new KafkaErrorHandlerConfiguration();

        var kafkaTemplate = org.mockito.Mockito
                .mock(org.springframework.kafka.core.KafkaTemplate.class);

        var recoverer = configuration.deadLetterPublishingRecoverer(
                kafkaTemplate,
                properties
        );

        var backOff = configuration.kafkaRetryBackOff(properties);

        var errorHandler = configuration.kafkaErrorHandler(
                recoverer,
                backOff
        );

        assertNotNull(errorHandler);
    }

    @Test
    void shouldClassifyPermanentExceptionsAsNotRetryable() throws Exception {
        KafkaRetryProperties properties = new KafkaRetryProperties(
                new KafkaRetryProperties.Retry(2000L, 3L),
                new KafkaRetryProperties.Dlt(
                        "transfer.requested.dlt",
                        "transfer-failure-group",
                        "transfer.requested.dlt.invalid",
                        2000L,
                        3L
                )
        );

        KafkaErrorHandlerConfiguration configuration =
                new KafkaErrorHandlerConfiguration();

        var kafkaTemplate = org.mockito.Mockito
                .mock(org.springframework.kafka.core.KafkaTemplate.class);

        var recoverer = configuration.deadLetterPublishingRecoverer(
                kafkaTemplate,
                properties
        );

        DefaultErrorHandler errorHandler = configuration.kafkaErrorHandler(
                recoverer,
                configuration.kafkaRetryBackOff(properties)
        );

        Method method = DefaultErrorHandler.class.getSuperclass()
                .getSuperclass()
                .getSuperclass()
                .getDeclaredMethod("getExceptionMatcher");

        method.setAccessible(true);

        ExceptionMatcher matcher =
                (ExceptionMatcher) method.invoke(errorHandler);

        assertFalse(matcher.match(new IllegalArgumentException("Evento inválido")));

        ObjectMapper objectMapper = new ObjectMapper();

        JacksonException jacksonException = assertThrows(
                JacksonException.class,
                () -> objectMapper.readTree("{")
        );

        assertFalse(matcher.match(jacksonException));

        assertTrue(matcher.match(new RuntimeException("Falha temporária")));
    }

    @Test
    void shouldSendPermanentExceptionsDirectlyToRecovery() throws Exception {
        KafkaRetryProperties properties = new KafkaRetryProperties(
                new KafkaRetryProperties.Retry(2000L, 3L),
                new KafkaRetryProperties.Dlt(
                        "transfer.requested.dlt",
                        "transfer-failure-group",
                        "transfer.requested.dlt.invalid",
                        2000L,
                        3L
                )
        );

        KafkaErrorHandlerConfiguration configuration =
                new KafkaErrorHandlerConfiguration();

        var kafkaTemplate = mock(KafkaTemplate.class);

        var recoverer = mock(DeadLetterPublishingRecoverer.class);

        DefaultErrorHandler errorHandler = configuration.kafkaErrorHandler(
                recoverer,
                configuration.kafkaRetryBackOff(properties)
        );

        List<Integer> attempts = new ArrayList<>();

        errorHandler.setRetryListeners(new RetryListener() {
            @Override
            public void failedDelivery(
                    ConsumerRecord<?, ?> record,
                    Exception exception,
                    int deliveryAttempt
            ) {
                attempts.add(deliveryAttempt);
            }
        });

        ConsumerRecord<String, String> record = new ConsumerRecord<>(
                "transfer.requested",
                0,
                0L,
                "transfer-123",
                "{}"
        );

        Consumer<?, ?> consumer = mock(Consumer.class);
        MessageListenerContainer container = mock(MessageListenerContainer.class);

        boolean handled = errorHandler.handleOne(
                new IllegalArgumentException("Evento inválido"),
                record,
                consumer,
                container
        );

        assertEquals(1, attempts.size());
        assertEquals(1, attempts.getFirst());
        verify(recoverer).accept(
                eq(record),
                eq(consumer),
                any(IllegalArgumentException.class)
        );
    }

    @Test
    void shouldRetryTransientExceptionsThreeTimesBeforeRecovery() {
        KafkaRetryProperties properties = new KafkaRetryProperties(
                new KafkaRetryProperties.Retry(2000L, 3L),
                new KafkaRetryProperties.Dlt(
                        "transfer.requested.dlt",
                        "transfer-failure-group",
                        "transfer.requested.dlt.invalid",
                        2000L,
                        3L
                )
        );

        KafkaErrorHandlerConfiguration configuration =
                new KafkaErrorHandlerConfiguration();

        DeadLetterPublishingRecoverer recoverer =
                mock(DeadLetterPublishingRecoverer.class);

        DefaultErrorHandler errorHandler = configuration.kafkaErrorHandler(
                recoverer,
                configuration.kafkaRetryBackOff(properties)
        );

        List<Integer> attempts = new ArrayList<>();

        errorHandler.setRetryListeners(new RetryListener() {
            @Override
            public void failedDelivery(
                    ConsumerRecord<?, ?> record,
                    Exception exception,
                    int deliveryAttempt
            ) {
                attempts.add(deliveryAttempt);
            }
        });

        ConsumerRecord<String, String> record = new ConsumerRecord<>(
                "transfer.requested",
                0,
                0L,
                "transfer-123",
                "{}"
        );

        Consumer<?, ?> consumer = mock(Consumer.class);
        MessageListenerContainer container = mock(MessageListenerContainer.class);

        RuntimeException exception =
                new RuntimeException("Falha temporária no processamento");

        for (int i = 0; i < 4; i++) {
            errorHandler.handleOne(
                    exception,
                    record,
                    consumer,
                    container
            );
        }

        assertEquals(List.of(1, 2, 3, 4), attempts);

        verify(recoverer, times(1)).accept(
                eq(record),
                eq(consumer),
                eq(exception)
        );
    }

    @Test
    void shouldPublishToDeadLetterTopicPreservingOriginalPartition() {
        KafkaRetryProperties properties = new KafkaRetryProperties(
                new KafkaRetryProperties.Retry(2000L, 3L),
                new KafkaRetryProperties.Dlt(
                        "transfer.requested.dlt",
                        "transfer-failure-group",
                        "transfer.requested.dlt.invalid",
                        2000L,
                        3L
                )
        );

        KafkaTemplate<String, String> kafkaTemplate =
                mock(KafkaTemplate.class);

        var sendResult = mock(
                org.springframework.kafka.support.SendResult.class
        );

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        KafkaErrorHandlerConfiguration configuration =
                new KafkaErrorHandlerConfiguration();

        var recoverer = configuration.deadLetterPublishingRecoverer(
                kafkaTemplate,
                properties
        );

        ConsumerRecord<String, String> originalRecord =
                new ConsumerRecord<>(
                        "transfer.requested",
                        2,
                        10L,
                        "transfer-123",
                        "{}"
                );

        Consumer<String, String> consumer = mock(Consumer.class);

        when(consumer.partitionsFor(
                eq("transfer.requested.dlt"),
                any(Duration.class)
        )).thenReturn(List.of(
                new PartitionInfo(
                        "transfer.requested.dlt",
                        2,
                        null,
                        new Node[0],
                        new Node[0]
                )
        ));

        recoverer.accept(
                originalRecord,
                consumer,
                new RuntimeException("Falha no processamento")
        );

        ArgumentCaptor<ProducerRecord<String, String>> captor =
                ArgumentCaptor.forClass(ProducerRecord.class);

        verify(kafkaTemplate).send(captor.capture());

        ProducerRecord<String, String> publishedRecord =
                captor.getValue();

        assertEquals("transfer.requested.dlt", publishedRecord.topic());
        assertEquals(2, publishedRecord.partition());
    }
}