
package br.com.davi.motortransferencias.domain.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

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
        assertEquals(OutboxEventStatus.PENDING, foundEvent.getStatus());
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
}
