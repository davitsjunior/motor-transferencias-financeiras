
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.ledger.entity.LedgerEntryType;
import br.com.davi.motortransferencias.domain.ledger.repository.LedgerEntryRepository;
import br.com.davi.motortransferencias.domain.messaging.entity.ProcessedEvent;
import br.com.davi.motortransferencias.domain.messaging.repository.OrphanEventRepository;
import br.com.davi.motortransferencias.domain.messaging.repository.ProcessedEventRepository;
import br.com.davi.motortransferencias.domain.messaging.service.OrphanEventService;
import br.com.davi.motortransferencias.domain.messaging.service.ProcessedEventService;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import br.com.davi.motortransferencias.domain.transfer.service.TransferSettlementService;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class TransferSettlementIntegrationTest {

    private static final String EVENT_TYPE = "TRANSFER_REQUESTED";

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
    private TransferRepository transferRepository;

    @Autowired
    private TransferSettlementService transferSettlementService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private ProcessedEventService processedEventService;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private OrphanEventRepository orphanEventRepository;

    @Autowired
    private OrphanEventService orphanEventService;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanDatabase() {
        processedEventRepository.deleteAll();
        ledgerEntryRepository.deleteAll();
        transferRepository.deleteAll();
        accountBalanceRepository.deleteAll();
        accountRepository.deleteAll();
        orphanEventRepository.deleteAll();

        // Reinicia os registros de métricas entre os testes.
        meterRegistry.clear();
    }

    @Test
    void shouldRollbackEntireSettlementWhenTransactionFails() {

        // Arrange: cria as contas
        Account source = accountRepository.saveAndFlush(
                new Account("300001", "Conta Origem")
        );

        Account destination = accountRepository.saveAndFlush(
                new Account("300002", "Conta Destino")
        );

        // Cria saldo da origem com R$ 500,00
        AccountBalance sourceBalance = new AccountBalance(source);
        sourceBalance.deposit(new BigDecimal("500.00"));
        sourceBalance.reserve(new BigDecimal("100.00"));

        accountBalanceRepository.saveAndFlush(sourceBalance);

        // Cria saldo do destino
        accountBalanceRepository.saveAndFlush(
                new AccountBalance(destination)
        );

        // Cria transferência pendente
        Transfer transfer = transferRepository.saveAndFlush(
                new Transfer(
                        source,
                        destination,
                        new BigDecimal("100.00"),
                        "rollback-test-001"
                )
        );

        Long transferId = transfer.getId();
        Long sourceId = source.getId();
        Long destinationId = destination.getId();

        UUID eventId = UUID.randomUUID();

        // Captura a métrica antes da transação.
        double settledBefore = meterRegistry
                .counter("transfers.settled")
                .count();

        // Act: liquida e provoca falha na mesma transação.
        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        assertThrows(
                RuntimeException.class,
                () -> transactionTemplate.execute(status -> {

                    transferSettlementService.settle(
                            transferId,
                            eventId,
                            EVENT_TYPE
                    );

                    throw new RuntimeException(
                            "Falha proposital para testar rollback"
                    );
                })
        );

        // Assert: consulta os dados após o rollback.
        AccountBalance updatedSource =
                accountBalanceRepository.findById(sourceId).orElseThrow();

        AccountBalance updatedDestination =
                accountBalanceRepository.findById(destinationId).orElseThrow();

        Transfer updatedTransfer =
                transferRepository.findById(transferId).orElseThrow();

        // A métrica não pode aumentar porque a transação sofreu rollback.
        assertEquals(
                settledBefore,
                meterRegistry.counter("transfers.settled").count(),
                0.0,
                "A métrica não deve ser incrementada em caso de rollback"
        );

        // O saldo disponível deve permanecer em R$ 400,00.
        assertEquals(
                0,
                new BigDecimal("400.00")
                        .compareTo(updatedSource.getAvailableBalance())
        );

        // A reserva deve permanecer em R$ 100,00.
        assertEquals(
                0,
                new BigDecimal("100.00")
                        .compareTo(updatedSource.getReservedBalance())
        );

        // O destino não deve receber o crédito.
        assertEquals(
                0,
                BigDecimal.ZERO
                        .compareTo(updatedDestination.getAvailableBalance())
        );

        // A transferência deve continuar pendente.
        assertEquals(
                TransferStatus.PENDING,
                updatedTransfer.getStatus()
        );

        // Os lançamentos do Ledger também devem sofrer rollback.
        assertEquals(
                0,
                ledgerEntryRepository.count(),
                "Os lançamentos do Ledger devem ser desfeitos no rollback"
        );

        // O evento processado também deve sofrer rollback.
        assertFalse(
                processedEventRepository.existsByEventId(eventId),
                "O evento processado deve ser desfeito no rollback"
        );
    }

    @Test
    void shouldPersistBalancedLedgerEntriesWhenSettlementSucceeds() {

        Account source = accountRepository.saveAndFlush(
                new Account("400001", "Conta Origem")
        );

        Account destination = accountRepository.saveAndFlush(
                new Account("400002", "Conta Destino")
        );

        AccountBalance sourceBalance = new AccountBalance(source);
        sourceBalance.deposit(new BigDecimal("500.00"));
        sourceBalance.reserve(new BigDecimal("100.00"));

        accountBalanceRepository.saveAndFlush(sourceBalance);

        accountBalanceRepository.saveAndFlush(
                new AccountBalance(destination)
        );

        Transfer transfer = transferRepository.saveAndFlush(
                new Transfer(
                        source,
                        destination,
                        new BigDecimal("100.00"),
                        "ledger-success-001"
                )
        );

        UUID eventId = UUID.randomUUID();

        // Captura a métrica antes da liquidação.
        double settledBefore = meterRegistry
                .counter("transfers.settled")
                .count();

        // Executa a liquidação.
        transferSettlementService.settle(
                transfer.getId(),
                eventId,
                EVENT_TYPE
        );

        // A chamada retorna após o commit da transação.
        // O listener AFTER_COMMIT já deve ter incrementado a métrica.
        assertEquals(
                settledBefore + 1,
                meterRegistry.counter("transfers.settled").count(),
                0.0,
                "A métrica deve ser incrementada após o commit"
        );

        var entries = ledgerEntryRepository.findAll();

        assertEquals(2, entries.size());

        var debit = entries.stream()
                .filter(entry -> entry.getType() == LedgerEntryType.DEBIT)
                .findFirst()
                .orElseThrow();

        var credit = entries.stream()
                .filter(entry -> entry.getType() == LedgerEntryType.CREDIT)
                .findFirst()
                .orElseThrow();

        // Confere as contas dos lançamentos.
        assertEquals(source.getId(), debit.getAccount().getId());
        assertEquals(destination.getId(), credit.getAccount().getId());

        // Confere os valores.
        assertEquals(
                0,
                new BigDecimal("100.00").compareTo(debit.getAmount())
        );

        assertEquals(
                0,
                new BigDecimal("100.00").compareTo(credit.getAmount())
        );

        // Confere o status da transferência.
        assertEquals(
                TransferStatus.COMPLETED,
                transferRepository.findById(transfer.getId())
                        .orElseThrow()
                        .getStatus()
        );

        // Confere a persistência do evento processado.
        assertTrue(
                processedEventRepository.existsByEventId(eventId),
                "O evento deve ser registrado após a liquidação"
        );
    }

    @Test
    void shouldPersistAndFindProcessedEventByEventId() {

        UUID eventId = UUID.randomUUID();

        ProcessedEvent event = new ProcessedEvent(
                eventId,
                EVENT_TYPE
        );

        processedEventRepository.saveAndFlush(event);

        assertTrue(processedEventRepository.existsByEventId(eventId));

        assertFalse(
                processedEventRepository.existsByEventId(UUID.randomUUID())
        );
    }

    @Test
    void shouldRegisterAndIdentifyProcessedEvent() {

        UUID eventId = UUID.randomUUID();

        assertFalse(processedEventService.isProcessed(eventId));

        processedEventService.register(eventId, EVENT_TYPE);

        assertTrue(processedEventService.isProcessed(eventId));
    }

    @Test
    void shouldPersistOrphanEventWithJsonPayload() {

        UUID eventId = UUID.randomUUID();

        String payload = """
            {
                "sourceAccountId": 27,
                "destinationAccountId": 28,
                "amount": 30.00
            }
            """;

        orphanEventService.register(
                eventId,
                "TRANSFER",
                "999",
                "TRANSFER_REQUESTED",
                payload,
                "Transfer not found: 999"
        );

        var orphanEvent = orphanEventRepository
                .findByEventId(eventId)
                .orElseThrow();

        assertEquals(eventId, orphanEvent.getEventId());
        assertEquals("TRANSFER", orphanEvent.getAggregateType());
        assertEquals("999", orphanEvent.getAggregateId());
        assertEquals("TRANSFER_REQUESTED", orphanEvent.getEventType());
        assertEquals("Transfer not found: 999", orphanEvent.getReason());
        assertNotNull(orphanEvent.getDetectedAt());
        assertEquals(
                objectMapper.readTree(payload),
                objectMapper.readTree(orphanEvent.getPayload())
        );
    }

    @Test
    void shouldKeepOrphanEventWhenOuterTransactionRollsBack() {
        UUID eventId = UUID.randomUUID();

        String payload = """
            {
                "sourceAccountId": 27,
                "destinationAccountId": 28,
                "amount": 30.00
            }
            """;

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        assertThrows(RuntimeException.class, () ->
                transactionTemplate.execute(status -> {
                    orphanEventService.register(
                            eventId,
                            "TRANSFER",
                            "999",
                            "TRANSFER_REQUESTED",
                            payload,
                            "Transfer not found: 999"
                    );

                    throw new RuntimeException("Forçando rollback da transação externa");
                })
        );

        assertTrue(orphanEventRepository.existsByEventId(eventId));
    }
}
