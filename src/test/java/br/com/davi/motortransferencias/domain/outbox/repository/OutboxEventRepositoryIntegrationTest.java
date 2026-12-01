
package br.com.davi.motortransferencias.domain.outbox.repository;

import br.com.davi.motortransferencias.domain.outbox.OutboxEventStatus;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Testcontainers
class OutboxEventRepositoryIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldPersistAndRetrieveOutboxEvent() {
        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "123",
                "TRANSFER_REQUESTED",
                """
                {
                    "transferId": 123,
                    "amount": 500.00,
                    "currency": "BRL"
                }
                """
        );

        OutboxEvent savedEvent = outboxEventRepository.saveAndFlush(event);

        OutboxEvent foundEvent = outboxEventRepository
                .findById(savedEvent.getId())
                .orElseThrow();

        assertNotNull(foundEvent.getId());
        assertNotNull(foundEvent.getEventId());
        assertEquals("TRANSFER", foundEvent.getAggregateType());
        assertEquals("123", foundEvent.getAggregateId());
        assertEquals("TRANSFER_REQUESTED", foundEvent.getEventType());
        Assertions.assertEquals(OutboxEventStatus.PENDING, foundEvent.getStatus());
        assertTrue(foundEvent.getPayload().contains("\"transferId\": 123"));
    }

    @Test
    void shouldCheckIfEventExistsByEventId() {
        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "456",
                "TRANSFER_REQUESTED",
                """
                {
                    "transferId": 456,
                    "amount": 250.00
                }
                """
        );

        OutboxEvent savedEvent = outboxEventRepository.saveAndFlush(event);

        UUID eventId = savedEvent.getEventId();

        assertTrue(outboxEventRepository.existsByEventId(eventId));
        assertFalse(outboxEventRepository.existsByEventId(UUID.randomUUID()));
    }

    @Test
    void shouldFindProcessingEventsWithExpiredLock() {

        OffsetDateTime now = OffsetDateTime.now();

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "789",
                "TRANSFER_REQUESTED",
                "{\"transferId\":789}"
        );

        OutboxEvent savedEvent = outboxEventRepository.saveAndFlush(event);

        OffsetDateTime expiredAt = now.minusMinutes(5);

        jdbcTemplate.update("""
        UPDATE outbox_events
        SET status = 'PROCESSING',
            locked_until = ?
        WHERE event_id = ?
        """,
                expiredAt,
                savedEvent.getEventId()
        );

        var events = outboxEventRepository.findEventsToProcess(
                now,
                10
        );

        assertEquals(1, events.size());
        assertEquals(
                savedEvent.getEventId(),
                events.getFirst().getEventId()
        );
    }
    @Test
    void shouldNotFindProcessingEventsWithValidLock() {
        // Arrange
        OffsetDateTime now = OffsetDateTime.now();

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "790",
                "TRANSFER_REQUESTED",
                "{\"transferId\":790}"
        );

        event.markAsProcessing(now.plusMinutes(5));

        outboxEventRepository.saveAndFlush(event);

        // Act
        var events = outboxEventRepository.findEventsToProcess(
                now,
                10
        );

        // Assert
        assertTrue(events.isEmpty());
    }
}
