package br.com.davi.motortransferencias.domain.messaging.service;

import br.com.davi.motortransferencias.domain.messaging.entity.OrphanEvent;
import br.com.davi.motortransferencias.domain.messaging.repository.OrphanEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrphanEventService {

    private final OrphanEventRepository orphanEventRepository;

    public OrphanEventService(OrphanEventRepository orphanEventRepository) {
        this.orphanEventRepository = orphanEventRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void register(
            UUID eventId,
            String aggregateType,
            String aggregateId,
            String eventType,
            String payload,
            String reason
    ) {
        validateRequiredFields(
                eventId,
                aggregateType,
                aggregateId,
                eventType,
                payload,
                reason
        );

        if (orphanEventRepository.existsByEventId(eventId)) {
            return;
        }

        OrphanEvent orphanEvent = new OrphanEvent(
                eventId,
                aggregateType,
                aggregateId,
                eventType,
                payload,
                reason
        );

        orphanEventRepository.save(orphanEvent);
    }

    private void validateRequiredFields(
            UUID eventId,
            String aggregateType,
            String aggregateId,
            String eventType,
            String payload,
            String reason
    ) {
        if (eventId == null) {
            throw new IllegalArgumentException("Event ID cannot be null");
        }

        if (aggregateType == null || aggregateType.isBlank()) {
            throw new IllegalArgumentException("Aggregate type cannot be blank");
        }

        if (aggregateId == null || aggregateId.isBlank()) {
            throw new IllegalArgumentException("Aggregate ID cannot be blank");
        }

        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("Event type cannot be blank");
        }

        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("Payload cannot be blank");
        }

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Reason cannot be blank");
        }
    }
}