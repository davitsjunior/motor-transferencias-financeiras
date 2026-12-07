
package br.com.davi.motortransferencias.domain.account;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class AccountBalanceIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17")
                    .withDatabaseName("motor_transferencias_test")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountBalanceRepository accountBalanceRepository;

    @Autowired
    private AccountBalanceService accountBalanceService;

    @BeforeEach
    void cleanDatabase() {
        accountBalanceRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void shouldPersistAccountAndBalance() {
        Account account = accountRepository.save(
                new Account("123456", "Davi")
        );

        AccountBalance balance = accountBalanceRepository.save(
                new AccountBalance(account)
        );

        assertNotNull(account.getId());
        assertNotNull(balance.getAccountId());
        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(balance.getAvailableBalance())
        );
    }

    @Test
    void shouldReserveBalanceSuccessfully() {
        Account account = accountRepository.save(
                new Account("654321", "Davi")
        );

        AccountBalance balance = new AccountBalance(account);
        balance.deposit(new BigDecimal("1000.00"));

        accountBalanceRepository.save(balance);

        accountBalanceService.reserve(
                account.getId(),
                new BigDecimal("300.00")
        );

        AccountBalance updatedBalance = accountBalanceRepository
                .findById(account.getId())
                .orElseThrow();

        assertEquals(
                0,
                new BigDecimal("700.00")
                        .compareTo(updatedBalance.getAvailableBalance())
        );

        assertEquals(
                0,
                new BigDecimal("300.00")
                        .compareTo(updatedBalance.getReservedBalance())
        );
    }

    @Test
    void shouldConsumeReservationAndPersistBalanceSuccessfully() {
        Account account = accountRepository.save(
                new Account("789012", "Davi")
        );

        AccountBalance balance = new AccountBalance(account);
        balance.deposit(new BigDecimal("1000.00"));

        accountBalanceRepository.save(balance);

        accountBalanceService.reserve(
                account.getId(),
                new BigDecimal("300.00")
        );

        accountBalanceService.consumeReservation(
                account.getId(),
                new BigDecimal("300.00")
        );

        AccountBalance updatedBalance = accountBalanceRepository
                .findById(account.getId())
                .orElseThrow();

        assertEquals(
                0,
                new BigDecimal("700.00")
                        .compareTo(updatedBalance.getAvailableBalance())
        );

        assertEquals(
                0,
                BigDecimal.ZERO
                        .compareTo(updatedBalance.getReservedBalance())
        );
    }

    @Test
    @Transactional
    void shouldFindAndLockBalancesOrderedByAccountId() {
        Account account1 = accountRepository.save(
                new Account("111111", "Conta 1")
        );

        Account account2 = accountRepository.save(
                new Account("222222", "Conta 2")
        );

        AccountBalance balance1 = new AccountBalance(account1);
        balance1.deposit(new BigDecimal("100.00"));
        accountBalanceRepository.save(balance1);

        AccountBalance balance2 = new AccountBalance(account2);
        balance2.deposit(new BigDecimal("200.00"));
        accountBalanceRepository.save(balance2);

        List<AccountBalance> balances =
                accountBalanceRepository.findAllByAccountIdsForUpdate(
                        List.of(account2.getId(), account1.getId())
                );

        assertEquals(2, balances.size());
        assertEquals(account1.getId(), balances.get(0).getAccount().getId());
        assertEquals(account2.getId(), balances.get(1).getAccount().getId());
    }
}
