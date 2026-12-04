
package br.com.davi.motortransferencias.domain.account;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "logging.level.org.hibernate.SQL=DEBUG"
})
@Testcontainers
class AccountBalanceConcurrencyTest {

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

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldBlockConcurrentReservationUntilFirstTransactionCommits()
            throws Exception {

        Account account = accountRepository.save(
                new Account("999999", "Conta de Teste")
        );

        AccountBalance balance = new AccountBalance(account);
        balance.deposit(new BigDecimal("1000.00"));
        accountBalanceRepository.save(balance);

        CountDownLatch firstTransactionLocked = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);
        CountDownLatch secondTransactionStarted = new CountDownLatch(1);

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            // Thread A: obtém o bloqueio e mantém a transação aberta.
            Future<Void> firstReservation = executor.submit(() -> {
                transactionTemplate.execute(status -> {
                    AccountBalance lockedBalance =
                            accountBalanceRepository
                                    .findByAccountIdForUpdate(account.getId())
                                    .orElseThrow();

                    firstTransactionLocked.countDown();

                    try {
                        if (!releaseFirstTransaction.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException(
                                    "Timeout aguardando liberação da primeira transação"
                            );
                        }
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(exception);
                    }

                    lockedBalance.reserve(new BigDecimal("800.00"));
                    return null;
                });

                return null;
            });

            assertTrue(
                    firstTransactionLocked.await(5, TimeUnit.SECONDS),
                    "A primeira transação deveria obter o bloqueio"
            );

            // Thread B: tenta reservar enquanto A mantém o bloqueio.
            Future<Boolean> secondReservation = executor.submit(() -> {
                secondTransactionStarted.countDown();

                try {
                    accountBalanceService.reserve(
                            account.getId(),
                            new BigDecimal("500.00")
                    );
                    return true;
                } catch (IllegalArgumentException exception) {
                    return false;
                }
            });

            assertTrue(
                    secondTransactionStarted.await(5, TimeUnit.SECONDS),
                    "A segunda operação deveria iniciar"
            );

            // Confirma no próprio PostgreSQL que B está esperando um lock.
            assertTrue(
                    waitForLockWait(5, TimeUnit.SECONDS),
                    "A segunda transação deveria estar aguardando o bloqueio no PostgreSQL"
            );

            // Libera A para atualizar e confirmar sua transação.
            releaseFirstTransaction.countDown();

            firstReservation.get(5, TimeUnit.SECONDS);

            // B prossegue, mas encontra apenas R$ 200 disponíveis.
            assertFalse(
                    secondReservation.get(5, TimeUnit.SECONDS),
                    "A segunda reserva deveria falhar por saldo insuficiente"
            );

            AccountBalance finalBalance =
                    accountBalanceRepository.findById(account.getId())
                            .orElseThrow();

            assertEquals(
                    0,
                    new BigDecimal("200.00")
                            .compareTo(finalBalance.getAvailableBalance())
            );

            assertEquals(
                    0,
                    new BigDecimal("800.00")
                            .compareTo(finalBalance.getReservedBalance())
            );

        } finally {
            releaseFirstTransaction.countDown();
            executor.shutdownNow();
        }
    }

    private boolean waitForLockWait(long timeout, TimeUnit unit) {
        long deadline = System.nanoTime() + unit.toNanos(timeout);

        while (System.nanoTime() < deadline) {
            Boolean waiting = jdbcTemplate.queryForObject(
                    """
                    SELECT EXISTS (
                        SELECT 1
                        FROM pg_stat_activity
                        WHERE wait_event_type = 'Lock'
                          AND query ILIKE '%account_balances%'
                          AND query ILIKE '%for no key update%'
                    )
                    """,
                    Boolean.class
            );

            if (Boolean.TRUE.equals(waiting)) {
                return true;
            }

            Thread.yield();
        }

        return false;
    }
}
