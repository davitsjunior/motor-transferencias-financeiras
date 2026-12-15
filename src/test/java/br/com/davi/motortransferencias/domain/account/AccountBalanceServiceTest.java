package br.com.davi.motortransferencias.domain.account;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.exception.AccountBalanceNotFoundException;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountBalanceServiceTest {

    @Mock
    private AccountBalanceRepository accountBalanceRepository;

    @InjectMocks
    private AccountBalanceService accountBalanceService;

    private Account account;
    private AccountBalance balance;

    @BeforeEach
    void setUp() {
        account = new Account("123456", "Davi");
        balance = new AccountBalance(account);
        balance.deposit(new BigDecimal("1000.00"));
    }

    @Test
    void shouldReserveAmountSuccessfully() {

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(balance));

        accountBalanceService.reserve(1L, new BigDecimal("300.00"));

        assertEquals(
                0,
                new BigDecimal("700.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                new BigDecimal("300.00").compareTo(balance.getReservedBalance())
        );

        verify(accountBalanceRepository).findByAccountIdForUpdate(1L);
    }

    @Test
    void shouldRejectReservationWhenBalanceDoesNotExist() {

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.empty());

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.reserve(1L, new BigDecimal("100.00"))
        );
    }

    @Test
    void shouldRejectReservationWhenBalanceIsInsufficient() {

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(balance));

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.reserve(1L, new BigDecimal("1500.00"))
        );
    }

    @Test
    void shouldRejectInvalidAmount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.reserve(1L, BigDecimal.ZERO)
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldReturnBalanceWhenAccountExists() {

        AccountBalance balance = mock(AccountBalance.class);

        when(accountBalanceRepository.findById(1L))
                .thenReturn(Optional.of(balance));

        when(balance.getAvailableBalance())
                .thenReturn(new BigDecimal("500.00"));

        when(balance.getReservedBalance())
                .thenReturn(new BigDecimal("100.00"));

        AccountBalance result = accountBalanceService.getBalance(1L);

        assertNotNull(result);
        assertEquals(
                new BigDecimal("500.00"),
                result.getAvailableBalance()
        );
        assertEquals(
                new BigDecimal("100.00"),
                result.getReservedBalance()
        );

        verify(accountBalanceRepository).findById(1L);
        verifyNoMoreInteractions(accountBalanceRepository);
    }

    @Test
    void shouldThrowExceptionWhenBalanceDoesNotExist() {

        when(accountBalanceRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                AccountBalanceNotFoundException.class,
                () -> accountBalanceService.getBalance(999L)
        );

        verify(accountBalanceRepository).findById(999L);
    }

    @Test
    void shouldRejectInvalidAccountId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.getBalance(0L)
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldDepositAmountSuccessfully() {

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(balance));

        accountBalanceService.deposit(1L, new BigDecimal("500.00"));

        assertEquals(
                0,
                new BigDecimal("1500.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getReservedBalance())
        );

        verify(accountBalanceRepository).findByAccountIdForUpdate(1L);
    }

    @Test
    void shouldRejectInvalidDepositAmount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.deposit(1L, BigDecimal.ZERO)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.deposit(1L, new BigDecimal("-100.00"))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.deposit(1L, null)
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldRejectInvalidAccountIdForDeposit() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.deposit(0L, new BigDecimal("100.00"))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.deposit(null, new BigDecimal("100.00"))
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldRejectDepositWhenBalanceDoesNotExist() {

        when(accountBalanceRepository.findByAccountIdForUpdate(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                AccountBalanceNotFoundException.class,
                () -> accountBalanceService.deposit(999L, new BigDecimal("100.00"))
        );

        verify(accountBalanceRepository).findByAccountIdForUpdate(999L);
    }

    @Test
    void shouldRejectDepositWhenAccountIsBlocked() {

        Account blockedAccount = mock(Account.class);

        when(blockedAccount.getStatus()).thenReturn(AccountStatus.BLOCKED);

        AccountBalance blockedBalance = mock(AccountBalance.class);

        when(blockedBalance.getAccount()).thenReturn(blockedAccount);

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(blockedBalance));

        assertThrows(
                IllegalStateException.class,
                () -> accountBalanceService.deposit(1L, new BigDecimal("100.00"))
        );

        verify(blockedBalance, never()).deposit(any());
    }

    @Test
    void shouldRejectDepositWhenAccountIsClosed() {

        Account closedAccount = mock(Account.class);

        when(closedAccount.getStatus()).thenReturn(AccountStatus.CLOSED);

        AccountBalance closedBalance = mock(AccountBalance.class);

        when(closedBalance.getAccount()).thenReturn(closedAccount);

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(closedBalance));

        assertThrows(
                IllegalStateException.class,
                () -> accountBalanceService.deposit(1L, new BigDecimal("100.00"))
        );

        verify(closedBalance, never()).deposit(any());
    }

    @Test
    void shouldReleaseReservationSuccessfully() {

        balance.reserve(new BigDecimal("300.00"));

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(balance));

        accountBalanceService.releaseReservation(
                1L,
                new BigDecimal("300.00")
        );

        assertEquals(
                0,
                new BigDecimal("1000.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getReservedBalance())
        );

        verify(accountBalanceRepository).findByAccountIdForUpdate(1L);
    }

    @Test
    void shouldRejectInvalidAccountIdForReservationRelease() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.releaseReservation(
                        0L, new BigDecimal("100.00"))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.releaseReservation(
                        null, new BigDecimal("100.00"))
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldRejectInvalidReservationReleaseAmount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.releaseReservation(1L, BigDecimal.ZERO)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.releaseReservation(
                        1L, new BigDecimal("-10.00"))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.releaseReservation(1L, null)
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldRejectReservationReleaseWhenBalanceDoesNotExist() {

        when(accountBalanceRepository.findByAccountIdForUpdate(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                AccountBalanceNotFoundException.class,
                () -> accountBalanceService.releaseReservation(
                        999L, new BigDecimal("100.00"))
        );

        verify(accountBalanceRepository).findByAccountIdForUpdate(999L);
    }

    @Test
    void shouldConsumeReservationSuccessfully() {

        balance.reserve(new BigDecimal("300.00"));

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(balance));

        accountBalanceService.consumeReservation(
                1L,
                new BigDecimal("300.00")
        );

        assertEquals(
                0,
                new BigDecimal("700.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getReservedBalance())
        );

        verify(accountBalanceRepository).findByAccountIdForUpdate(1L);
    }

    @Test
    void shouldRejectInvalidAccountIdForReservationConsumption() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.consumeReservation(
                        0L, new BigDecimal("100.00"))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.consumeReservation(
                        null, new BigDecimal("100.00"))
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldRejectInvalidReservationConsumptionAmount() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.consumeReservation(1L, BigDecimal.ZERO)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.consumeReservation(
                        1L, new BigDecimal("-10.00"))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.consumeReservation(1L, null)
        );

        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldRejectReservationConsumptionWhenBalanceDoesNotExist() {

        when(accountBalanceRepository.findByAccountIdForUpdate(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                AccountBalanceNotFoundException.class,
                () -> accountBalanceService.consumeReservation(
                        999L, new BigDecimal("100.00"))
        );

        verify(accountBalanceRepository).findByAccountIdForUpdate(999L);
    }

    @Test
    void shouldRejectReservationConsumptionWhenReservedBalanceIsInsufficient() {

        balance.reserve(new BigDecimal("50.00"));

        when(accountBalanceRepository.findByAccountIdForUpdate(1L))
                .thenReturn(Optional.of(balance));

        assertThrows(
                IllegalArgumentException.class,
                () -> accountBalanceService.consumeReservation(
                        1L, new BigDecimal("60.00"))
        );

        assertEquals(
                0,
                new BigDecimal("950.00").compareTo(balance.getAvailableBalance())
        );

        assertEquals(
                0,
                new BigDecimal("50.00").compareTo(balance.getReservedBalance())
        );
    }
}