package br.com.davi.motortransferencias.domain.outbox.service;

import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import br.com.davi.motortransferencias.domain.outbox.policy.OutboxRetryPolicy;
import br.com.davi.motortransferencias.domain.outbox.repository.OutboxEventRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class OutboxEventService {

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxRetryPolicy retryPolicy;

    public OutboxEventService(OutboxEventRepository outboxEventRepository, OutboxRetryPolicy retryPolicy) {
        this.outboxEventRepository = outboxEventRepository;
        this.retryPolicy = retryPolicy;
    }

    @Transactional
    public List<OutboxEvent> claimPendingEvents(
            int batchSize,
            long lockDurationSeconds
    ) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException(
                    "O tamanho do lote deve ser maior que zero"
            );
        }

        if (lockDurationSeconds <= 0) {
            throw new IllegalArgumentException(
                    "A duração do bloqueio deve ser maior que zero"
            );
        }

        OffsetDateTime now = OffsetDateTime.now();

        List<OutboxEvent> events =
                outboxEventRepository.findEventsToProcess(
                        now,
                        batchSize
                );

        OffsetDateTime lockedUntil = now.plusSeconds(lockDurationSeconds);

        events.forEach(event -> event.markAsProcessing(lockedUntil));

        return events;
    }

    @Transactional
    public void registerFailure(
            UUID eventId,
            String error,
            int maxAttempts
    ) {
        if (eventId == null) {
            throw new IllegalArgumentException("Event ID is required");
        }

        if (error == null || error.isBlank()) {
            throw new IllegalArgumentException("Error description is required");
        }

        if (maxAttempts <= 0) {
            throw new IllegalArgumentException("Max attempts must be positive");
        }

        OutboxEvent event = outboxEventRepository.findByEventIdForUpdate(eventId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Outbox event not found: " + eventId
                ));

        OffsetDateTime nextAttemptAt = null;

        if (event.getAttempts() + 1 < maxAttempts) {
            nextAttemptAt = retryPolicy.calculateNextAttemptAt(
                    event.getAttempts() + 1
            );
        }

        event.registerFailure(error, maxAttempts, nextAttemptAt);
    }

    @Transactional
    public void registerPublished(UUID eventId) {

        if (eventId == null) {
            throw new IllegalArgumentException("Event ID is required");
        }

        OutboxEvent event = outboxEventRepository
                .findByEventIdForUpdate(eventId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Outbox event not found: " + eventId
                ));

        event.markAsPublished();
    }

    @Transactional
    public OutboxEvent createEvent(
            String aggregateType,
            String aggregateId,
            String eventType,
            String payload
    ) {
        OutboxEvent event = new OutboxEvent(
                aggregateType,
                aggregateId,
                eventType,
                payload
        );

        return outboxEventRepository.save(event);
    }
}