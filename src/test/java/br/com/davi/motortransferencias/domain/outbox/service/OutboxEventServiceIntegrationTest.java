
package br.com.davi.motortransferencias.domain.outbox.service;

import br.com.davi.motortransferencias.domain.outbox.OutboxEventStatus;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import br.com.davi.motortransferencias.domain.outbox.policy.OutboxRetryPolicy;
import br.com.davi.motortransferencias.domain.outbox.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class OutboxEventServiceIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17")
                    .withDatabaseName("motor_transferencias")
                    .withUsername("motor_app")
                    .withPassword("motor_dev_123");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 5);
        registry.add("spring.datasource.hikari.minimum-idle", () -> 2);
    }

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxEventService outboxEventService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxRetryPolicy retryPolicy;

    @BeforeEach
    void cleanDatabase() {
        outboxEventRepository.deleteAll();
    }

    @Test
    void shouldPersistClaimedEventsAsProcessing() {

        OutboxEvent event1 = new OutboxEvent(
                "TRANSFER", "101", "TRANSFER_REQUESTED",
                "{\"transferId\":101}"
        );

        OutboxEvent event2 = new OutboxEvent(
                "TRANSFER", "102", "TRANSFER_REQUESTED",
                "{\"transferId\":102}"
        );

        outboxEventRepository.saveAll(List.of(event1, event2));

        List<OutboxEvent> claimedEvents =
                outboxEventService.claimPendingEvents(10, 60);

        assertEquals(2, claimedEvents.size());

        List<OutboxEvent> persistedEvents =
                outboxEventRepository.findAll();

        assertEquals(2, persistedEvents.size());

        assertTrue(persistedEvents.stream().allMatch(
                event -> event.getStatus() == OutboxEventStatus.PROCESSING
        ));

        assertTrue(persistedEvents.stream().allMatch(
                event -> event.getLockedUntil() != null
        ));
    }

    @Test
    void shouldNotClaimEventsAlreadyProcessing() {

        OutboxEvent event = new OutboxEvent(
                "TRANSFER", "201", "TRANSFER_REQUESTED",
                "{\"transferId\":201}"
        );

        outboxEventRepository.save(event);

        List<OutboxEvent> firstClaim =
                outboxEventService.claimPendingEvents(10, 60);

        List<OutboxEvent> secondClaim =
                outboxEventService.claimPendingEvents(10, 60);

        assertEquals(1, firstClaim.size());
        assertEquals(OutboxEventStatus.PROCESSING,
                firstClaim.getFirst().getStatus());

        assertTrue(secondClaim.isEmpty());
    }

    @Test
    void shouldRespectBatchSizeWhenClaimingEvents() {

        OutboxEvent event1 = new OutboxEvent(
                "TRANSFER", "301", "TRANSFER_REQUESTED",
                "{\"transferId\":301}"
        );

        OutboxEvent event2 = new OutboxEvent(
                "TRANSFER", "302", "TRANSFER_REQUESTED",
                "{\"transferId\":302}"
        );

        OutboxEvent event3 = new OutboxEvent(
                "TRANSFER", "303", "TRANSFER_REQUESTED",
                "{\"transferId\":303}"
        );

        outboxEventRepository.saveAll(List.of(event1, event2, event3));

        List<OutboxEvent> claimedEvents =
                outboxEventService.claimPendingEvents(2, 60);

        assertEquals(2, claimedEvents.size());
        assertTrue(claimedEvents.stream().allMatch(
                event -> event.getStatus() == OutboxEventStatus.PROCESSING
        ));
    }

    @Test
    void shouldReclaimProcessingEventWithExpiredLock() {

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "901",
                "TRANSFER_REQUESTED",
                "{\"transferId\":901}"
        );

        OutboxEvent savedEvent = outboxEventRepository.saveAndFlush(event);

        OffsetDateTime expiredAt = OffsetDateTime.now().minusMinutes(5);

        jdbcTemplate.update("""
            UPDATE outbox_events
            SET status = 'PROCESSING',
                locked_until = ?
            WHERE event_id = ?
            """,
                expiredAt,
                savedEvent.getEventId()
        );

        OffsetDateTime beforeClaim = OffsetDateTime.now();

        List<OutboxEvent> reclaimedEvents =
                outboxEventService.claimPendingEvents(10, 60);

        assertEquals(1, reclaimedEvents.size());

        OutboxEvent reclaimedEvent = reclaimedEvents.getFirst();

        assertEquals(
                savedEvent.getEventId(),
                reclaimedEvent.getEventId()
        );

        assertEquals(
                OutboxEventStatus.PROCESSING,
                reclaimedEvent.getStatus()
        );

        assertTrue(reclaimedEvent.getLockedUntil().isAfter(beforeClaim));

        List<OutboxEvent> secondClaim =
                outboxEventService.claimPendingEvents(10, 60);

        assertTrue(secondClaim.isEmpty());
    }


    @Test
    void shouldPersistFailureAndScheduleNextAttempt() {

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "501",
                "TRANSFER_REQUESTED",
                "{\"transferId\":501}"
        );

        OutboxEvent savedEvent = outboxEventRepository.saveAndFlush(event);

        outboxEventService.claimPendingEvents(10, 60);

        OffsetDateTime beforeFailure = OffsetDateTime.now();

        outboxEventService.registerFailure(
                savedEvent.getEventId(),
                "Kafka unavailable",
                3
        );

        OutboxEvent persistedEvent = outboxEventRepository
                .findByEventId(savedEvent.getEventId())
                .orElseThrow();

        assertEquals(OutboxEventStatus.PENDING, persistedEvent.getStatus());
        assertEquals(1, persistedEvent.getAttempts());
        assertEquals("Kafka unavailable", persistedEvent.getLastError());
        assertNull(persistedEvent.getLockedUntil());

        assertNotNull(persistedEvent.getNextAttemptAt());

        assertTrue(
                persistedEvent.getNextAttemptAt()
                        .isAfter(beforeFailure.plusSeconds(9))
        );
    }


    @Test
    void shouldPersistDeadStatusWhenMaxAttemptsReached() {

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "502",
                "TRANSFER_REQUESTED",
                "{\"transferId\":502}"
        );

        OutboxEvent savedEvent = outboxEventRepository.saveAndFlush(event);

        outboxEventService.claimPendingEvents(10, 60);

        outboxEventService.registerFailure(
                savedEvent.getEventId(),
                "Kafka unavailable",
                1
        );

        OutboxEvent persistedEvent = outboxEventRepository
                .findByEventId(savedEvent.getEventId())
                .orElseThrow();

        assertEquals(OutboxEventStatus.DEAD, persistedEvent.getStatus());
        assertEquals(1, persistedEvent.getAttempts());
        assertEquals("Kafka unavailable", persistedEvent.getLastError());
        assertNull(persistedEvent.getLockedUntil());
        assertNull(persistedEvent.getPublishedAt());
    }

    @Test
    void shouldPersistPublishedEventSuccessfully() {

        OutboxEvent event = new OutboxEvent(
                "TRANSFER",
                "301",
                "TRANSFER_REQUESTED",
                "{\"transferId\":301}"
        );

        OutboxEvent savedEvent = outboxEventRepository.saveAndFlush(event);

        List<OutboxEvent> claimedEvents =
                outboxEventService.claimPendingEvents(1, 60);

        assertEquals(1, claimedEvents.size());
        assertEquals(
                OutboxEventStatus.PROCESSING,
                claimedEvents.getFirst().getStatus()
        );

        outboxEventService.registerPublished(savedEvent.getEventId());

        OutboxEvent publishedEvent = outboxEventRepository
                .findByEventId(savedEvent.getEventId())
                .orElseThrow();

        assertEquals(
                OutboxEventStatus.PUBLISHED,
                publishedEvent.getStatus()
        );

        assertNotNull(publishedEvent.getPublishedAt());
        assertNull(publishedEvent.getLockedUntil());
    }
}
