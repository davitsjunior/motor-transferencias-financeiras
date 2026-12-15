package br.com.davi.motortransferencias.domain.messaging.service;

import br.com.davi.motortransferencias.domain.messaging.entity.OrphanEvent;
import br.com.davi.motortransferencias.domain.messaging.repository.OrphanEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrphanEventServiceTest {

    @Mock
    private OrphanEventRepository orphanEventRepository;

    @InjectMocks
    private OrphanEventService orphanEventService;

    private UUID eventId;

    @BeforeEach
    void setUp() {
        eventId = UUID.randomUUID();
    }

    @Test
    void shouldRegisterOrphanEventWhenItDoesNotExist() {
        when(orphanEventRepository.existsByEventId(eventId)).thenReturn(false);

        orphanEventService.register(
                eventId,
                "TRANSFER",
                "16",
                "TRANSFER_REQUESTED",
                "{\"transferId\":16}",
                "Transfer not found"
        );

        ArgumentCaptor<OrphanEvent> captor =
                ArgumentCaptor.forClass(OrphanEvent.class);

        verify(orphanEventRepository).save(captor.capture());

        OrphanEvent savedEvent = captor.getValue();

        assertEquals(eventId, savedEvent.getEventId());
        assertEquals("TRANSFER", savedEvent.getAggregateType());
        assertEquals("16", savedEvent.getAggregateId());
        assertEquals("TRANSFER_REQUESTED", savedEvent.getEventType());
        assertEquals("{\"transferId\":16}", savedEvent.getPayload());
        assertEquals("Transfer not found", savedEvent.getReason());
    }

    @Test
    void shouldNotRegisterOrphanEventWhenItAlreadyExists() {
        when(orphanEventRepository.existsByEventId(eventId)).thenReturn(true);

        orphanEventService.register(
                eventId,
                "TRANSFER",
                "16",
                "TRANSFER_REQUESTED",
                "{\"transferId\":16}",
                "Transfer not found"
        );

        verify(orphanEventRepository, never()).save(any(OrphanEvent.class));
    }

    @Test
    void shouldRejectNullEventId() {
        assertThrows(IllegalArgumentException.class, () ->
                orphanEventService.register(
                        null, "TRANSFER", "16", "TRANSFER_REQUESTED",
                        "{\"transferId\":16}", "Transfer not found"
                )
        );

        verifyNoInteractions(orphanEventRepository);
    }

    @Test
    void shouldRejectBlankAggregateType() {
        assertInvalidField("", "16", "TRANSFER_REQUESTED");
    }

    @Test
    void shouldRejectBlankAggregateId() {
        assertInvalidField("TRANSFER", " ", "TRANSFER_REQUESTED");
    }

    @Test
    void shouldRejectBlankEventType() {
        assertInvalidField("TRANSFER", "16", "");
    }

    @Test
    void shouldRejectBlankPayload() {
        assertThrows(IllegalArgumentException.class, () ->
                orphanEventService.register(
                        eventId, "TRANSFER", "16", "TRANSFER_REQUESTED",
                        " ", "Transfer not found"
                )
        );

        verifyNoInteractions(orphanEventRepository);
    }

    @Test
    void shouldRejectBlankReason() {
        assertThrows(IllegalArgumentException.class, () ->
                orphanEventService.register(
                        eventId, "TRANSFER", "16", "TRANSFER_REQUESTED",
                        "{\"transferId\":16}", " "
                )
        );

        verifyNoInteractions(orphanEventRepository);
    }

    private void assertInvalidField(
            String aggregateType,
            String aggregateId,
            String eventType
    ) {
        assertThrows(IllegalArgumentException.class, () ->
                orphanEventService.register(
                        eventId,
                        aggregateType,
                        aggregateId,
                        eventType,
                        "{\"transferId\":16}",
                        "Transfer not found"
                )
        );

        verifyNoInteractions(orphanEventRepository);
    }
}