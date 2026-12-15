package br.com.davi.motortransferencias.infrastructure.messaging.kafka;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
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
    @Qualifier("kafkaErrorHandler")
    private DefaultErrorHandler kafkaErrorHandler;

    @Autowired
    @Qualifier("dltErrorHandler")
    private DefaultErrorHandler dltErrorHandler;

    @Test
    void shouldRegisterConfiguredErrorHandlersInKafkaListenerContainers() {
        var containers = registry.getListenerContainers();

        assertFalse(
                containers.isEmpty(),
                "Nenhum container Kafka foi registrado"
        );

        boolean mainHandlerFound = false;
        boolean dltHandlerFound = false;

        for (var container : containers) {

            assertInstanceOf(
                    AbstractMessageListenerContainer.class,
                    container
            );

            var kafkaContainer =
                    (AbstractMessageListenerContainer<?, ?>) container;

            var configuredHandler = kafkaContainer.getCommonErrorHandler();

            if (configuredHandler == kafkaErrorHandler) {
                mainHandlerFound = true;
            }

            if (configuredHandler == dltErrorHandler) {
                dltHandlerFound = true;
            }

            assertTrue(
                    configuredHandler == kafkaErrorHandler
                            || configuredHandler == dltErrorHandler,
                    "Container Kafka recebeu um ErrorHandler não configurado"
            );
        }

        assertTrue(
                mainHandlerFound,
                "O consumidor principal não recebeu o kafkaErrorHandler"
        );

        assertTrue(
                dltHandlerFound,
                "O consumidor DLT não recebeu o dltErrorHandler"
        );
    }
}
