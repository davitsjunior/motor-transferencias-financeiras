
package br.com.davi.motortransferencias.domain.transfer.service;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.ledger.service.LedgerService;
import br.com.davi.motortransferencias.domain.messaging.service.ProcessedEventService;
import br.com.davi.motortransferencias.domain.transfer.TransferStatus;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.exception.TransferNotFoundException;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferSettlementServiceTest {

    private static final UUID EVENT_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final String EVENT_TYPE = "TRANSFER_REQUESTED";

    @Mock
    private TransferRepository transferRepository;

    @Mock
    private AccountBalanceRepository accountBalanceRepository;

    @Mock
    private LedgerService ledgerService;

    @Mock
    private ProcessedEventService processedEventService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TransferSettlementService transferSettlementService;

    @Test
    void shouldSettleTransferSuccessfully() {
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

        AccountBalance sourceBalance = new AccountBalance(source);
        AccountBalance destinationBalance = new AccountBalance(destination);

        ReflectionTestUtils.setField(sourceBalance, "accountId", 1L);
        ReflectionTestUtils.setField(destinationBalance, "accountId", 2L);

        sourceBalance.deposit(new BigDecimal("500.00"));
        sourceBalance.reserve(new BigDecimal("100.00"));

        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(false);

        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(transfer));

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(sourceBalance));

        when(accountBalanceRepository.findByAccountIdForUpdate(2L))
                .thenReturn(Optional.of(destinationBalance));

        transferSettlementService.settle(10L, EVENT_ID, EVENT_TYPE);

        assertEquals(TransferStatus.COMPLETED, transfer.getStatus());

        assertEquals(
                0,
                sourceBalance.getAvailableBalance()
                        .compareTo(new BigDecimal("400.00"))
        );

        assertEquals(
                0,
                sourceBalance.getReservedBalance()
                        .compareTo(BigDecimal.ZERO)
        );

        assertEquals(
                0,
                destinationBalance.getAvailableBalance()
                        .compareTo(new BigDecimal("100.00"))
        );

        verify(processedEventService, times(2)).isProcessed(EVENT_ID);
        verify(transferRepository).findByIdForUpdate(10L);
        verify(accountBalanceRepository).findByAccountIdForUpdate(1L);
        verify(accountBalanceRepository).findByAccountIdForUpdate(2L);
        verify(ledgerService).recordTransfer(transfer);
        verify(processedEventService).register(EVENT_ID, EVENT_TYPE);
    }

    @Test
    void shouldNotSettleTransferWhenEventWasAlreadyProcessed() {
        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(true);

        transferSettlementService.settle(10L, EVENT_ID, EVENT_TYPE);

        verify(processedEventService).isProcessed(EVENT_ID);

        verifyNoInteractions(
                transferRepository,
                accountBalanceRepository,
                ledgerService
        );

        verify(processedEventService, never())
                .register(any(), anyString());
    }

    @Test
    void shouldThrowExceptionWhenTransferDoesNotExist() {
        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(false);

        when(transferRepository.findByIdForUpdate(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                TransferNotFoundException.class,
                () -> transferSettlementService.settle(
                        999L, EVENT_ID, EVENT_TYPE
                )
        );

        verify(transferRepository).findByIdForUpdate(999L);

        verifyNoInteractions(accountBalanceRepository, ledgerService);

        verify(processedEventService, never())
                .register(any(), anyString());
    }

    @Test
    void shouldNotSettleTransferWhenStatusIsNotPending() {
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

        transfer.markAsProcessing();
        transfer.complete();

        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(false);

        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(transfer));

        assertThrows(
                IllegalStateException.class,
                () -> transferSettlementService.settle(
                        10L, EVENT_ID, EVENT_TYPE
                )
        );

        verify(transferRepository).findByIdForUpdate(10L);

        verifyNoInteractions(accountBalanceRepository, ledgerService);

        verify(processedEventService, never())
                .register(any(), anyString());
    }

    @Test
    void shouldNotSettleTransferWhenReservedBalanceIsInsufficient() {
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

        AccountBalance sourceBalance = new AccountBalance(source);
        AccountBalance destinationBalance = new AccountBalance(destination);

        ReflectionTestUtils.setField(sourceBalance, "accountId", 1L);
        ReflectionTestUtils.setField(destinationBalance, "accountId", 2L);

        sourceBalance.deposit(new BigDecimal("500.00"));

        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(false);

        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(transfer));

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(sourceBalance));

        when(accountBalanceRepository.findByAccountIdForUpdate(2L))
                .thenReturn(Optional.of(destinationBalance));

        assertThrows(
                IllegalArgumentException.class,
                () -> transferSettlementService.settle(
                        10L, EVENT_ID, EVENT_TYPE
                )
        );

        assertEquals(
                0,
                sourceBalance.getAvailableBalance()
                        .compareTo(new BigDecimal("500.00"))
        );

        assertEquals(
                0,
                sourceBalance.getReservedBalance()
                        .compareTo(BigDecimal.ZERO)
        );

        assertEquals(
                0,
                destinationBalance.getAvailableBalance()
                        .compareTo(BigDecimal.ZERO)
        );

        verifyNoInteractions(ledgerService);

        verify(processedEventService, never())
                .register(any(), anyString());
    }

    @Test
    void shouldLockAccountBalancesInAscendingOrder() {
        Account source = new Account("1002", "Conta Origem");
        Account destination = new Account("1001", "Conta Destino");

        ReflectionTestUtils.setField(source, "id", 2L);
        ReflectionTestUtils.setField(destination, "id", 1L);

        Transfer transfer = new Transfer(
                source,
                destination,
                new BigDecimal("100.00"),
                "idempotency-456"
        );

        ReflectionTestUtils.setField(transfer, "id", 20L);

        AccountBalance sourceBalance = new AccountBalance(source);
        AccountBalance destinationBalance = new AccountBalance(destination);

        ReflectionTestUtils.setField(sourceBalance, "accountId", 2L);
        ReflectionTestUtils.setField(destinationBalance, "accountId", 1L);

        sourceBalance.deposit(new BigDecimal("500.00"));
        sourceBalance.reserve(new BigDecimal("100.00"));

        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(false);

        when(transferRepository.findByIdForUpdate(20L))
                .thenReturn(Optional.of(transfer));

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(destinationBalance));

        when(accountBalanceRepository.findByAccountIdForUpdate(2L))
                .thenReturn(Optional.of(sourceBalance));

        transferSettlementService.settle(20L, EVENT_ID, EVENT_TYPE);

        InOrder inOrder = inOrder(accountBalanceRepository);

        inOrder.verify(accountBalanceRepository)
                .findByAccountIdForUpdate(1L);

        inOrder.verify(accountBalanceRepository)
                .findByAccountIdForUpdate(2L);

        assertEquals(TransferStatus.COMPLETED, transfer.getStatus());

        verify(processedEventService).register(EVENT_ID, EVENT_TYPE);
    }

    @Test
    void shouldNotSettleTransferWhenEventIsProcessedAfterAcquiringLock() {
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

        when(processedEventService.isProcessed(EVENT_ID))
                .thenReturn(false, true);

        when(transferRepository.findByIdForUpdate(10L))
                .thenReturn(Optional.of(transfer));

        transferSettlementService.settle(10L, EVENT_ID, EVENT_TYPE);

        assertEquals(TransferStatus.PENDING, transfer.getStatus());

        verify(processedEventService, times(2)).isProcessed(EVENT_ID);
        verify(transferRepository).findByIdForUpdate(10L);

        verifyNoInteractions(accountBalanceRepository, ledgerService);

        verify(processedEventService, never())
                .register(any(), anyString());
    }
}
