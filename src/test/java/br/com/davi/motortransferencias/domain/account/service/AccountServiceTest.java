
package br.com.davi.motortransferencias.domain.account.service;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.exception.AccountAlreadyExistsException;
import br.com.davi.motortransferencias.domain.account.exception.AccountNotFoundException;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private AccountBalanceRepository accountBalanceRepository;

    @InjectMocks
    private AccountService accountService;

    @Test
    void shouldCreateAccountWithZeroBalance() {

        when(accountRepository.existsByAccountNumber("12345"))
                .thenReturn(false);

        when(accountRepository.save(any(Account.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Account result = accountService.createAccount(
                "12345",
                "Davi Tomas"
        );

        assertNotNull(result);
        assertEquals("12345", result.getAccountNumber());
        assertEquals("Davi Tomas", result.getHolderName());

        ArgumentCaptor<AccountBalance> balanceCaptor =
                ArgumentCaptor.forClass(AccountBalance.class);

        verify(accountBalanceRepository).save(balanceCaptor.capture());

        AccountBalance savedBalance = balanceCaptor.getValue();

        assertEquals(
                BigDecimal.ZERO,
                savedBalance.getAvailableBalance()
        );

        assertEquals(
                BigDecimal.ZERO,
                savedBalance.getReservedBalance()
        );

        verify(accountRepository).save(any(Account.class));
    }

    @Test
    void shouldRejectBlankAccountNumber() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountService.createAccount("", "Davi Tomas")
        );

        verifyNoInteractions(accountRepository, accountBalanceRepository);
    }

    @Test
    void shouldRejectBlankHolderName() {

        assertThrows(
                IllegalArgumentException.class,
                () -> accountService.createAccount("12345", " ")
        );

        verifyNoInteractions(accountRepository, accountBalanceRepository);
    }

    @Test
    void shouldRejectDuplicateAccountNumber() {

        when(accountRepository.existsByAccountNumber("12345"))
                .thenReturn(true);

        assertThrows(
                AccountAlreadyExistsException.class,
                () -> accountService.createAccount("12345", "Davi Tomas")
        );

        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldReturnAccountWhenIdExists() {

        Account account = new Account("12345", "Davi Tomas");

        when(accountRepository.findById(1L))
                .thenReturn(Optional.of(account));

        Account result = accountService.getAccount(1L);

        assertNotNull(result);
        assertEquals("12345", result.getAccountNumber());
        assertEquals("Davi Tomas", result.getHolderName());

        verify(accountRepository).findById(1L);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(accountBalanceRepository);
    }

    @Test
    void shouldThrowExceptionWhenAccountDoesNotExist() {

        when(accountRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                AccountNotFoundException.class,
                () -> accountService.getAccount(999L)
        );

        verify(accountRepository).findById(999L);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(accountBalanceRepository);
    }
}
