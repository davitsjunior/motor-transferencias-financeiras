
package br.com.davi.motortransferencias.domain.outbox.entity;

import br.com.davi.motortransferencias.domain.outbox.OutboxEventStatus;
import jakarta.persistence.*;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "aggregate_type", nullable = false, length = 50)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 100)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxEventStatus status;

    @Column(nullable = false)
    private Integer attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private OffsetDateTime nextAttemptAt;

    @Column(name = "locked_until")
    private OffsetDateTime lockedUntil;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    protected OutboxEvent() {
        // Construtor exigido pelo JPA
    }

    public OutboxEvent(
            String aggregateType,
            String aggregateId,
            String eventType,
            String payload
    ) {
        this.eventId = UUID.randomUUID();
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = OutboxEventStatus.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = OffsetDateTime.now();
        this.createdAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public String getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxEventStatus getStatus() {
        return status;
    }

    public Integer getAttempts() {
        return attempts;
    }

    public OffsetDateTime getNextAttemptAt() {
        return nextAttemptAt;
    }

    public OffsetDateTime getLockedUntil() {
        return lockedUntil;
    }

    public String getLastError() {
        return lastError;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getPublishedAt() {
        return publishedAt;
    }


    public void markAsProcessing(OffsetDateTime lockedUntil) {

        if (lockedUntil == null || !lockedUntil.isAfter(OffsetDateTime.now())) {
            throw new IllegalArgumentException(
                    "Lock expiration must be in the future"
            );
        }

        if (this.status == OutboxEventStatus.PROCESSING) {

            if (this.lockedUntil == null ||
                    this.lockedUntil.isAfter(OffsetDateTime.now())) {
                throw new IllegalStateException(
                        "Processing event still has a valid lock"
                );
            }

        } else if (this.status != OutboxEventStatus.PENDING) {

            throw new IllegalStateException(
                    "Only pending or expired processing events can be processed"
            );
        }

        this.status = OutboxEventStatus.PROCESSING;
        this.lockedUntil = lockedUntil;
    }


    public void markAsPublished() {
        if (this.status != OutboxEventStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only processing events can be published"
            );
        }

        this.status = OutboxEventStatus.PUBLISHED;
        this.publishedAt = OffsetDateTime.now();
        this.lockedUntil = null;
        this.lastError = null;
    }


    public void registerFailure(
            String error,
            int maxAttempts,
            OffsetDateTime nextAttemptAt
    ) {
        if (this.status != OutboxEventStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only processing events can register failures"
            );
        }

        if (maxAttempts <= 0) {
            throw new IllegalArgumentException(
                    "Maximum attempts must be positive"
            );
        }

        if (error == null || error.isBlank()) {
            throw new IllegalArgumentException(
                    "Error description is required"
            );
        }

        if (this.attempts + 1 < maxAttempts && nextAttemptAt == null) {
            throw new IllegalArgumentException(
                    "Next attempt date is required"
            );
        }

        this.attempts++;
        this.lastError = error;
        this.lockedUntil = null;

        if (this.attempts >= maxAttempts) {
            this.status = OutboxEventStatus.DEAD;
            return;
        }

        this.status = OutboxEventStatus.PENDING;
        this.nextAttemptAt = nextAttemptAt;
    }
}
