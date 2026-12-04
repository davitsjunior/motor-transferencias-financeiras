
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.outbox.service.OutboxEventService;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import br.com.davi.motortransferencias.domain.transfer.service.TransferService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Testcontainers
class TransferServiceIntegrationTest {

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
    private TransferService transferService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountBalanceRepository accountBalanceRepository;

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private OutboxEventService outboxEventService;

    @AfterEach
    void removeTestConstraint() {
        jdbcTemplate.execute("""
            ALTER TABLE transfers
            DROP CONSTRAINT IF EXISTS chk_test_force_transfer_failure
            """);
    }

    @Test
    void shouldRollbackBalanceReservationWhenTransferPersistenceFails() {

        // Arrange: cria as contas
        Account sourceAccount = accountRepository.saveAndFlush(
                new Account("400001", "Conta de origem")
        );

        Account destinationAccount = accountRepository.saveAndFlush(
                new Account("400002", "Conta de destino")
        );

        // Arrange: disponibiliza R$ 1.000,00 na conta de origem
        AccountBalance balance = new AccountBalance(sourceAccount);
        balance.deposit(new BigDecimal("1000.00"));

        accountBalanceRepository.saveAndFlush(balance);

        // Simula uma falha de persistência no banco.
        // Esta constraint existe somente durante este teste.
        jdbcTemplate.execute("""
            ALTER TABLE transfers
            ADD CONSTRAINT chk_test_force_transfer_failure
            CHECK (amount < 0)
            """);

        // Act + Assert: a transferência de R$ 500,00 deve falhar
        assertThrows(
                DataIntegrityViolationException.class,
                () -> transferService.initiateTransfer(
                        sourceAccount.getId(),
                        destinationAccount.getId(),
                        new BigDecimal("500.00"),
                        "rollback-transfer-test-001"
                )
        );

        // Assert: a reserva também deve ter sido desfeita
        AccountBalance finalBalance = accountBalanceRepository
                .findById(sourceAccount.getId())
                .orElseThrow();

        assertEquals(
                0,
                new BigDecimal("1000.00").compareTo(
                        finalBalance.getAvailableBalance()
                ),
                "O saldo disponível deve voltar para R$ 1.000,00"
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(finalBalance.getReservedBalance()),
                "O saldo reservado deve voltar para zero"
        );

        assertEquals(
                0,
                transferRepository.count(),
                "Nenhuma transferência deve permanecer persistida"
        );
    }

    @Test
    void shouldRollbackTransferAndBalanceReservationWhenOutboxPersistenceFails() {

        // Arrange: cria as contas
        Account sourceAccount = accountRepository.saveAndFlush(
                new Account("500001", "Conta de origem")
        );

        Account destinationAccount = accountRepository.saveAndFlush(
                new Account("500002", "Conta de destino")
        );

        // Arrange: disponibiliza R$ 1.000,00
        AccountBalance balance = new AccountBalance(sourceAccount);
        balance.deposit(new BigDecimal("1000.00"));

        accountBalanceRepository.saveAndFlush(balance);

        // Simula falha na criação do evento Outbox
        org.mockito.Mockito.doThrow(
                new IllegalStateException("Falha simulada no Outbox")
        ).when(outboxEventService).createEvent(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );

        // Act + Assert
        assertThrows(
                IllegalStateException.class,
                () -> transferService.initiateTransfer(
                        sourceAccount.getId(),
                        destinationAccount.getId(),
                        new BigDecimal("500.00"),
                        "rollback-outbox-test-001"
                )
        );

        // Assert: saldo disponível restaurado
        AccountBalance finalBalance = accountBalanceRepository
                .findById(sourceAccount.getId())
                .orElseThrow();

        assertEquals(
                0,
                new BigDecimal("1000.00").compareTo(
                        finalBalance.getAvailableBalance()
                )
        );

        // Assert: saldo reservado zerado
        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(finalBalance.getReservedBalance())
        );

        // Assert: transferência desfeita
        assertEquals(0, transferRepository.count());

        // Assert: nenhum evento Outbox persistido
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM outbox_events",
                        Long.class
                )
        );
    }
}
