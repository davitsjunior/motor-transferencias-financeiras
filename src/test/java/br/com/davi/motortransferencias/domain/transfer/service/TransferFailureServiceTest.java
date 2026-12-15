package br.com.davi.motortransferencias.domain.transfer.service;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.messaging.service.ProcessedEventService;
import br.com.davi.motortransferencias.domain.transfer.TransferStatus;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.event.TransferFailedEvent;
import br.com.davi.motortransferencias.domain.transfer.exception.TransferNotFoundException;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferFailureServiceTest {

    private static final UUID EVENT_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock
    private TransferRepository transferRepository;

    @Mock
    private AccountBalanceService accountBalanceService;

    @Mock
    private ProcessedEventService processedEventService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TransferFailureService transferFailureService;

    private Transfer createTransfer() {
        Account source = new Account("1001", "Conta Origem");
        Account destination = new Account("1002", "Conta Destino");

        ReflectionTestUtils.setField(source, "id", 1L);
        ReflectionTestUtils.setField(destination, "id", 2L);

        Transfer transfer = new Transfer(
                source,
                destination,
                new BigDecimal("100.00"),
                "idempotency-123"
        );

        ReflectionTestUtils.setField(transfer, "id", 10L);

        return transfer;
    }

    @Test
    void shouldFailTransferPermanentlyAndReleaseReservation() {
        Transfer transfer = createTransfer();

        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(transfer));

        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(false);

        transferFailureService.failPermanently(10L, EVENT_ID);

        assertEquals(TransferStatus.FAILED, transfer.getStatus());

        verify(accountBalanceService).releaseReservation(
                1L,
                new BigDecimal("100.00")
        );

        verify(processedEventService)
                .register(EVENT_ID, "TRANSFER_FAILED");

        verify(eventPublisher).publishEvent(
                new TransferFailedEvent(10L)
        );
    }

    @Test
    void shouldNotFailTransferWhenEventWasAlreadyProcessed() {
        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(createTransfer()));

        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(true);

        transferFailureService.failPermanently(10L, EVENT_ID);

        verify(processedEventService).isProcessed(EVENT_ID);

        verifyNoInteractions(accountBalanceService, eventPublisher);

        verify(processedEventService, never())
                .register(any(), anyString());
    }

    @Test
    void shouldNotFailCompletedTransfer() {
        Transfer transfer = createTransfer();
        transfer.markAsProcessing();
        transfer.complete();

        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(transfer));

        transferFailureService.failPermanently(10L, EVENT_ID);

        assertEquals(TransferStatus.COMPLETED, transfer.getStatus());

        verifyNoInteractions(
                processedEventService,
                accountBalanceService,
                eventPublisher
        );
    }

    @Test
    void shouldNotReleaseReservationWhenTransferIsAlreadyFailed() {
        Transfer transfer = createTransfer();
        transfer.failPermanently();

        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(transfer));

        transferFailureService.failPermanently(10L, EVENT_ID);

        assertEquals(TransferStatus.FAILED, transfer.getStatus());

        verifyNoInteractions(
                processedEventService,
                accountBalanceService,
                eventPublisher
        );
    }

    @Test
    void shouldThrowExceptionWhenTransferDoesNotExist() {
        when(transferRepository.findByIdForUpdate(999L))
                .thenReturn(Optional.empty());

        assertThrows(TransferNotFoundException.class, () ->
                transferFailureService.failPermanently(
                        999L,
                        UUID.randomUUID()
                )
        );

        verifyNoInteractions(
                accountBalanceService,
                eventPublisher
        );
    }

    @Test
    void shouldRejectInvalidTransferId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> transferFailureService.failPermanently(
                        0L, EVENT_ID
                )
        );

        verifyNoInteractions(transferRepository);
    }

    @Test
    void shouldRejectNullEventId() {
        assertThrows(
                IllegalArgumentException.class,
                () -> transferFailureService.failPermanently(
                        10L, null
                )
        );

        verifyNoInteractions(transferRepository);
    }
}