package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.config.KafkaRetryProperties;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

@Configuration
public class KafkaErrorHandlerConfiguration {

    @Bean
    public FixedBackOff kafkaRetryBackOff(
            KafkaRetryProperties properties
    ) {
        return new FixedBackOff(
                properties.retry().intervalMs(),
                properties.retry().maxAttempts()
        );
    }

    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(
            KafkaTemplate<String, String> kafkaTemplate,
            KafkaRetryProperties properties
    ) {
        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, exception) -> new TopicPartition(
                                properties.dlt().topic(),
                                record.partition()
                        )
                );

        recoverer.setFailIfSendResultIsError(true);

        return recoverer;
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            @Qualifier("deadLetterPublishingRecoverer")
            DeadLetterPublishingRecoverer recoverer,
            FixedBackOff kafkaRetryBackOff
    ) {
        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(recoverer, kafkaRetryBackOff);

        errorHandler.addNotRetryableExceptions(
                IllegalArgumentException.class,
                JacksonException.class
        );

        return errorHandler;
    }
}