
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.account.AccountStatus;
import br.com.davi.motortransferencias.domain.outbox.service.OutboxEventService;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import br.com.davi.motortransferencias.domain.transfer.service.TransferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private AccountBalanceService accountBalanceService;

    @Mock
    private TransferRepository transferRepository;

    @Mock
    private OutboxEventService outboxEventService;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private TransferService transferService;

    private Account sourceAccount;
    private Account destinationAccount;

    @BeforeEach
    void setUp() {
        sourceAccount = new Account("300001", "Davi");
        destinationAccount = new Account("300002", "Junior");
    }

    @Test
    void shouldInitiateTransferSuccessfully() throws Exception {
        BigDecimal amount = new BigDecimal("250.00");

        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(2L))
                .thenReturn(Optional.of(destinationAccount));

        when(transferRepository.save(any(Transfer.class)))
                .thenAnswer(invocation -> {
                    Transfer transfer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(transfer, "id", 100L);

                    return transfer;
                });

        when(objectMapper.writeValueAsString(any()))
                .thenReturn("""
                    {
                      "sourceAccountId": 1,
                      "destinationAccountId": 2,
                      "amount": 250.00
                    }
                    """);

        Transfer result = transferService.initiateTransfer(1L, 2L, amount);

        assertNotNull(result);
        assertEquals(TransferStatus.PENDING, result.getStatus());
        assertEquals(0, amount.compareTo(result.getAmount()));

        verify(accountBalanceService).reserve(1L, amount);
        verify(transferRepository).save(any(Transfer.class));

        verify(outboxEventService).createEvent(
                eq("TRANSFER"),
                anyString(),
                eq("TRANSFER_REQUESTED"),
                anyString()
        );
    }

    @Test
    void shouldRejectWhenSourceAccountDoesNotExist() {
        when(accountRepository.findById(1L))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () ->
                transferService.initiateTransfer(
                        1L, 2L, new BigDecimal("100.00")
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository);
    }

    @Test
    void shouldRejectWhenDestinationAccountDoesNotExist() {
        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(2L))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () ->
                transferService.initiateTransfer(
                        1L, 2L, new BigDecimal("100.00")
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository);
    }

    @Test
    void shouldRejectBlockedSourceAccount() {
        Account blockedAccount = mock(Account.class);

        when(blockedAccount.getStatus()).thenReturn(AccountStatus.BLOCKED);
        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(blockedAccount));
        when(accountRepository.findById(2L))
                .thenReturn(Optional.of(destinationAccount));

        assertThrows(IllegalStateException.class, () ->
                transferService.initiateTransfer(
                        1L, 2L, new BigDecimal("100.00")
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository);
    }

    @Test
    void shouldRejectClosedDestinationAccount() {
        Account closedAccount = mock(Account.class);

        when(closedAccount.getStatus()).thenReturn(AccountStatus.CLOSED);
        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(sourceAccount));
        when(accountRepository.findById(2L))
                .thenReturn(Optional.of(closedAccount));

        assertThrows(IllegalStateException.class, () ->
                transferService.initiateTransfer(
                        1L, 2L, new BigDecimal("100.00")
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository);
    }

    @Test
    void shouldNotSaveTransferWhenReservationFails() {
        BigDecimal amount = new BigDecimal("500.00");

        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(2L))
                .thenReturn(Optional.of(destinationAccount));

        doThrow(new IllegalArgumentException("Insufficient available balance"))
                .when(accountBalanceService).reserve(1L, amount);

        assertThrows(IllegalArgumentException.class, () ->
                transferService.initiateTransfer(1L, 2L, amount)
        );

        verify(transferRepository, never()).save(any(Transfer.class));
    }

    @Test
    void shouldNotSaveTransferWhenAmountIsInvalid() {
        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(2L))
                .thenReturn(Optional.of(destinationAccount));

        assertThrows(IllegalArgumentException.class, () ->
                transferService.initiateTransfer(
                        1L, 2L, BigDecimal.ZERO
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository);
    }


    @Test
    void shouldPropagateExceptionWhenOutboxCreationFails() throws Exception {
        BigDecimal amount = new BigDecimal("250.00");

        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(2L))
                .thenReturn(Optional.of(destinationAccount));

        when(transferRepository.save(any(Transfer.class)))
                .thenAnswer(invocation -> {
                    Transfer transfer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(transfer, "id", 100L);
                    return transfer;
                });

        when(objectMapper.writeValueAsString(any()))
                .thenReturn("{\"sourceAccountId\":1}");

        doThrow(new IllegalStateException("Database unavailable"))
                .when(outboxEventService)
                .createEvent(anyString(), anyString(), anyString(), anyString());

        assertThrows(IllegalStateException.class, () ->
                transferService.initiateTransfer(1L, 2L, amount)
        );

        verify(accountBalanceService).reserve(1L, amount);
        verify(transferRepository).save(any(Transfer.class));
        verify(outboxEventService).createEvent(
                eq("TRANSFER"),
                eq("100"),
                eq("TRANSFER_REQUESTED"),
                anyString()
        );
    }

}
