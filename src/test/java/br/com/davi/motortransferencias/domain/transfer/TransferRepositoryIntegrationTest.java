
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DataJpaTest
@Testcontainers
class TransferRepositoryIntegrationTest {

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
    private TransferRepository transferRepository;

    @BeforeEach
    void cleanDatabase() {
        transferRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void shouldPersistTransferSuccessfully() {
        Account source = accountRepository.save(
                new Account("200001", "Davi")
        );

        Account destination = accountRepository.save(
                new Account("200002", "Junior")
        );

        String idempotencyKey = "repository-test-001";

        Transfer transfer = new Transfer(
                source,
                destination,
                new BigDecimal("250.00"),
                idempotencyKey
        );

        Transfer saved = transferRepository.saveAndFlush(transfer);

        assertNotNull(saved.getId());
        assertEquals(TransferStatus.PENDING, saved.getStatus());

        assertEquals(
                0,
                new BigDecimal("250.00").compareTo(saved.getAmount())
        );

        assertEquals(idempotencyKey, saved.getIdempotencyKey());
        assertEquals(source.getId(), saved.getSourceAccount().getId());
        assertEquals(destination.getId(), saved.getDestinationAccount().getId());
    }

    @Test
    void shouldFindTransferById() {
        Account source = accountRepository.save(
                new Account("200003", "João")
        );

        Account destination = accountRepository.save(
                new Account("200004", "Pedro")
        );

        String idempotencyKey = "repository-test-002";

        Transfer transfer = transferRepository.saveAndFlush(
                new Transfer(
                        source,
                        destination,
                        new BigDecimal("100.00"),
                        idempotencyKey
                )
        );

        Transfer found = transferRepository.findById(transfer.getId())
                .orElseThrow();

        assertEquals(transfer.getId(), found.getId());
        assertEquals(TransferStatus.PENDING, found.getStatus());
        assertEquals(idempotencyKey, found.getIdempotencyKey());
    }

    @Test
    void shouldFindTransferByIdForUpdate() {
        Account source = accountRepository.save(
                new Account("200005", "Origem")
        );

        Account destination = accountRepository.save(
                new Account("200006", "Destino")
        );

        Transfer transfer = transferRepository.saveAndFlush(
                new Transfer(
                        source,
                        destination,
                        new BigDecimal("150.00"),
                        "repository-test-003"
                )
        );

        Transfer found = transferRepository
                .findByIdForUpdate(transfer.getId())
                .orElseThrow();

        assertNotNull(found.getId());
        assertEquals(transfer.getId(), found.getId());
        assertEquals(TransferStatus.PENDING, found.getStatus());
        assertEquals(
                0,
                new BigDecimal("150.00").compareTo(found.getAmount())
        );
    }
}
