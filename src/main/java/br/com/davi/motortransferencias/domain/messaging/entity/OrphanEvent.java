package br.com.davi.motortransferencias.domain.messaging.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "orphan_events",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_orphan_events_event_id",
                        columnNames = "event_id"
                )
        },
        indexes = {
                @Index(name = "idx_orphan_events_detected_at", columnList = "detected_at"),
                @Index(name = "idx_orphan_events_aggregate", columnList = "aggregate_type, aggregate_id")
        }
)
public class OrphanEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "aggregate_type", nullable = false, length = 100)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 100)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "detected_at", nullable = false, updatable = false)
    private OffsetDateTime detectedAt;

    protected OrphanEvent() {
    }

    public OrphanEvent(
            UUID eventId,
            String aggregateType,
            String aggregateId,
            String eventType,
            String payload,
            String reason
    ) {
        this.eventId = eventId;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.reason = reason;
        this.detectedAt = OffsetDateTime.now();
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

    public String getReason() {
        return reason;
    }

    public OffsetDateTime getDetectedAt() {
        return detectedAt;
    }
}