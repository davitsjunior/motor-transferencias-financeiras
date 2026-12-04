package br.com.davi.motortransferencias.domain.account;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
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
}