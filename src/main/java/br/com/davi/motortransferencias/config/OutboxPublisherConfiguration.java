package br.com.davi.motortransferencias.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({
        OutboxPublisherProperties.class,
        KafkaRetryProperties.class
})
public class OutboxPublisherConfiguration {
}