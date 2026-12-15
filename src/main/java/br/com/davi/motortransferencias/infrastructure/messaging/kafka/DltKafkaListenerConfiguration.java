
package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import br.com.davi.motortransferencias.config.KafkaRetryProperties;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class DltKafkaListenerConfiguration {

    @Bean
    public DeadLetterPublishingRecoverer dltInvalidMessageRecoverer(
            KafkaTemplate<String, String> kafkaTemplate,
            KafkaRetryProperties properties
    ) {
        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, exception) -> new TopicPartition(
                                properties.dlt().invalidTopic(),
                                record.partition()
                        )
                );

        recoverer.setFailIfSendResultIsError(true);

        return recoverer;
    }

    @Bean
    public DefaultErrorHandler dltErrorHandler(
            DeadLetterPublishingRecoverer dltInvalidMessageRecoverer,
            KafkaRetryProperties properties
    ) {
        return new DefaultErrorHandler(
                dltInvalidMessageRecoverer,
                new FixedBackOff(
                        properties.dlt().intervalMs(),
                        properties.dlt().maxAttempts()
                )
        );
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String>
    dltKafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory,
            @Qualifier("dltErrorHandler") DefaultErrorHandler dltErrorHandler
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();

        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(dltErrorHandler);

        factory.getContainerProperties().setAckMode(
                ContainerProperties.AckMode.MANUAL_IMMEDIATE
        );

        return factory;
    }
}
