
package br.com.davi.motortransferencias.domain.outbox.repository;

import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxEventRepository
        extends JpaRepository<OutboxEvent, Long> {

    boolean existsByEventId(UUID eventId);

    Optional<OutboxEvent> findByEventId(UUID eventId);

    @Query(value = """
        SELECT *
        FROM outbox_events
        WHERE (
            (status = 'PENDING' AND next_attempt_at <= :now)
            OR
            (status = 'PROCESSING' AND locked_until <= :now)
        )
        ORDER BY created_at, id
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<OutboxEvent> findEventsToProcess(
            @Param("now") OffsetDateTime now,
            @Param("batchSize") int batchSize
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT event
        FROM OutboxEvent event
        WHERE event.eventId = :eventId
        """)
    Optional<OutboxEvent> findByEventIdForUpdate(
            @Param("eventId") UUID eventId
    );
}
