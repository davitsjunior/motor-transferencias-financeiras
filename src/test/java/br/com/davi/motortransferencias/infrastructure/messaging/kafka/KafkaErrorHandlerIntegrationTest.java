package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.AbstractMessageListenerContainer;
import org.springframework.kafka.listener.DefaultErrorHandler;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false"
})
class KafkaErrorHandlerIntegrationTest {

    @Autowired
    private KafkaListenerEndpointRegistry registry;

    @Autowired
    private DefaultErrorHandler errorHandler;

    @Test
    void shouldRegisterConfiguredErrorHandlerInKafkaListenerContainer() {
        var containers = registry.getListenerContainers();

        assertFalse(
                containers.isEmpty(),
                "Nenhum container Kafka foi registrado"
        );

        containers.forEach(container -> {
            assertInstanceOf(
                    AbstractMessageListenerContainer.class,
                    container
            );

            var kafkaContainer =
                    (AbstractMessageListenerContainer<?, ?>) container;

            assertSame(
                    errorHandler,
                    kafkaContainer.getCommonErrorHandler(),
                    "O container não recebeu o DefaultErrorHandler configurado"
            );
        });
    }
}
