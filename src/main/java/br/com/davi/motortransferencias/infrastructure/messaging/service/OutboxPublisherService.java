
package br.com.davi.motortransferencias.infrastructure.messaging.service;

import br.com.davi.motortransferencias.config.OutboxPublisherProperties;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import br.com.davi.motortransferencias.domain.outbox.service.OutboxEventService;
import br.com.davi.motortransferencias.infrastructure.messaging.OutboxEventPublisher;
import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEventMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class OutboxPublisherService {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisherService.class);

    private final OutboxEventService outboxEventService;
    private final TransferRequestedEventMapper eventMapper;
    private final OutboxEventPublisher eventPublisher;
    private final OutboxPublisherProperties properties;

    public OutboxPublisherService(
            OutboxEventService outboxEventService,
            TransferRequestedEventMapper eventMapper,
            OutboxEventPublisher eventPublisher,
            OutboxPublisherProperties properties
    ) {
        this.outboxEventService = outboxEventService;
        this.eventMapper = eventMapper;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    @Scheduled(
            initialDelayString = "${app.outbox.publisher.initial-delay-ms:0}",
            fixedDelayString = "${app.outbox.publisher.fixed-delay-ms}"
    )
    public void publishPendingEvents() {

        log.debug("Iniciando ciclo de publicação do Outbox");

        var events = outboxEventService.claimPendingEvents(
                properties.batchSize(),
                properties.lockDurationSeconds()
        );

        log.info("Eventos reivindicados do Outbox: {}", events.size());

        for (OutboxEvent event : events) {
            try {
                var transferEvent = eventMapper.toEvent(event);

                eventPublisher.publish(transferEvent);

            } catch (Exception exception) {
                outboxEventService.registerFailure(
                        event.getEventId(),
                        exception.getMessage() != null
                                ? exception.getMessage()
                                : exception.getClass().getSimpleName(),
                        properties.maxAttempts()
                );

                log.error(
                        "Falha ao publicar evento do Outbox. eventId={}",
                        event.getEventId(),
                        exception
                );

                continue;
            }

            outboxEventService.registerPublished(event.getEventId());

            log.info(
                    "Evento publicado com sucesso no Kafka. eventId={}",
                    event.getEventId()
            );
        }
    }
}
