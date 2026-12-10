
package br.com.davi.motortransferencias;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.ledger.repository.LedgerEntryRepository;
import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import br.com.davi.motortransferencias.domain.outbox.repository.OutboxEventRepository;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.exception.IdempotencyConflictException;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import br.com.davi.motortransferencias.domain.transfer.service.TransferService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@ActiveProfiles("test")
class TransferAtomicityIntegrationTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AccountBalanceRepository accountBalanceRepository;

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @MockitoSpyBean
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private TransferService transferService;

    @BeforeEach
    void cleanDatabase() {
        outboxEventRepository.deleteAll();
        ledgerEntryRepository.deleteAll();
        transferRepository.deleteAll();
        accountBalanceRepository.deleteAll();
        accountRepository.deleteAll();
    }

    @Test
    void shouldRollbackTransferAndBalanceWhenOutboxCreationFails() {

        // 1. Cria duas contas reais no PostgreSQL.
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Account source = accountRepository.save(
                new Account("SRC-" + suffix, "Conta de origem")
        );

        Account destination = accountRepository.save(
                new Account("DST-" + suffix, "Conta de destino")
        );

        // 2. Cria os saldos e deposita R$ 100,00 na origem.
        AccountBalance sourceBalance = new AccountBalance(source);
        sourceBalance.deposit(new BigDecimal("100.00"));

        accountBalanceRepository.save(sourceBalance);
        accountBalanceRepository.save(new AccountBalance(destination));

        // 3. Simula falha na persistência do evento da Outbox.
        doThrow(new IllegalStateException("Falha simulada na Outbox"))
                .when(outboxEventRepository)
                .save(any(OutboxEvent.class));

        // 4. Solicita transferência de R$ 30,00.
        assertThrows(IllegalStateException.class, () ->
                transferService.initiateTransfer(
                        source.getId(),
                        destination.getId(),
                        new BigDecimal("30.00"),
                        "rollback-test-" + suffix
                )
        );

        // 5. Verifica se o saldo original foi preservado.
        AccountBalance balanceAfterFailure =
                accountBalanceRepository.findById(source.getId())
                        .orElseThrow();

        assertEquals(
                0,
                balanceAfterFailure.getAvailableBalance()
                        .compareTo(new BigDecimal("100.00")),
                "O saldo disponível deve permanecer em R$ 100,00"
        );

        assertEquals(
                0,
                balanceAfterFailure.getReservedBalance()
                        .compareTo(BigDecimal.ZERO),
                "Nenhum valor deve permanecer reservado"
        );

        // 6. Confirma que a transferência foi revertida.
        assertEquals(
                0,
                transferRepository.count(),
                "A transferência não deve ser persistida"
        );

        // 7. Confirma que nenhum evento foi persistido.
        assertEquals(
                0,
                outboxEventRepository.count(),
                "Nenhum evento deve ser persistido na Outbox"
        );
    }

    @Test
    void shouldReturnExistingTransferWhenSameIdempotencyKeyAndPayloadAreUsed() {

        // 1. Cria duas contas reais.
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Account source = accountRepository.save(
                new Account("SRC-" + suffix, "Conta de origem")
        );

        Account destination = accountRepository.save(
                new Account("DST-" + suffix, "Conta de destino")
        );

        // 2. Deposita R$ 100,00 na conta de origem.
        AccountBalance sourceBalance = new AccountBalance(source);
        sourceBalance.deposit(new BigDecimal("100.00"));

        accountBalanceRepository.save(sourceBalance);
        accountBalanceRepository.save(new AccountBalance(destination));

        // 3. Define os mesmos dados para as duas solicitações.
        BigDecimal amount = new BigDecimal("30.00");
        String idempotencyKey = "idempotency-test-" + suffix;

        // 4. Primeira solicitação: cria a transferência.
        Transfer firstTransfer = transferService.initiateTransfer(
                source.getId(),
                destination.getId(),
                amount,
                idempotencyKey
        );

        // 5. Segunda solicitação: recupera a transferência existente.
        Transfer secondTransfer = transferService.initiateTransfer(
                source.getId(),
                destination.getId(),
                amount,
                idempotencyKey
        );

        // 6. Ambas devem retornar a mesma transferência.
        assertNotNull(firstTransfer.getId());

        assertEquals(
                firstTransfer.getId(),
                secondTransfer.getId(),
                "A segunda solicitação deve retornar a transferência original"
        );

        // 7. Confirma que o saldo foi reservado apenas uma vez.
        AccountBalance balanceAfterRequests =
                accountBalanceRepository.findById(source.getId())
                        .orElseThrow();

        assertEquals(
                0,
                balanceAfterRequests.getAvailableBalance()
                        .compareTo(new BigDecimal("70.00"))
        );

        assertEquals(
                0,
                balanceAfterRequests.getReservedBalance()
                        .compareTo(new BigDecimal("30.00"))
        );

        // 8. Confirma que existe somente uma transferência.
        assertEquals(1, transferRepository.count());

        // 9. Confirma que existe somente um evento real na Outbox.
        List<OutboxEvent> events = outboxEventRepository.findAll();

        assertEquals(1, events.size());

        OutboxEvent event = events.get(0);

        assertEquals("TRANSFER", event.getAggregateType());
        assertEquals(
                firstTransfer.getId().toString(),
                event.getAggregateId()
        );
        assertEquals("TRANSFER_REQUESTED", event.getEventType());
        assertEquals("PENDING", event.getStatus().name());
        assertNotNull(event.getEventId());
        assertNotNull(event.getPayload());
    }

    @Test
    void shouldRejectSameIdempotencyKeyWithDifferentPayload() {

        // 1. Cria duas contas.
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        Account source = accountRepository.save(
                new Account("SRC-" + suffix, "Conta de origem")
        );

        Account destination = accountRepository.save(
                new Account("DST-" + suffix, "Conta de destino")
        );

        // 2. Deposita R$ 100,00 na conta de origem.
        AccountBalance sourceBalance = new AccountBalance(source);
        sourceBalance.deposit(new BigDecimal("100.00"));

        accountBalanceRepository.save(sourceBalance);
        accountBalanceRepository.save(new AccountBalance(destination));

        // 3. Primeira solicitação: R$ 30,00.
        String idempotencyKey = "conflict-test-" + suffix;

        Transfer firstTransfer = transferService.initiateTransfer(
                source.getId(),
                destination.getId(),
                new BigDecimal("30.00"),
                idempotencyKey
        );

        // 4. Segunda solicitação: mesma chave, valor diferente.
        assertThrows(
                IdempotencyConflictException.class,
                () -> transferService.initiateTransfer(
                        source.getId(),
                        destination.getId(),
                        new BigDecimal("50.00"),
                        idempotencyKey
                )
        );

        // 5. Confirma que a transferência original permanece.
        assertEquals(1, transferRepository.count());
        assertNotNull(firstTransfer.getId());

        // 6. Confirma que somente R$ 30,00 foram reservados.
        AccountBalance balanceAfterConflict =
                accountBalanceRepository.findById(source.getId())
                        .orElseThrow();

        assertEquals(
                0,
                balanceAfterConflict.getAvailableBalance()
                        .compareTo(new BigDecimal("70.00"))
        );

        assertEquals(
                0,
                balanceAfterConflict.getReservedBalance()
                        .compareTo(new BigDecimal("30.00"))
        );

        // 7. Confirma que existe somente um evento na Outbox.
        assertEquals(1, outboxEventRepository.count());
    }

    @Test
    void shouldCreateOnlyOneTransferWhenSameRequestIsExecutedConcurrently()
            throws Exception {

        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // 1. Cria as contas.
        Account source = accountRepository.save(
                new Account("SRC-" + suffix, "Conta de origem")
        );

        Account destination = accountRepository.save(
                new Account("DST-" + suffix, "Conta de destino")
        );

        // 2. Deposita R$ 100,00 na conta de origem.
        AccountBalance sourceBalance = new AccountBalance(source);
        sourceBalance.deposit(new BigDecimal("100.00"));

        accountBalanceRepository.save(sourceBalance);
        accountBalanceRepository.save(new AccountBalance(destination));

        // 3. Ambas as requisições utilizarão os mesmos dados.
        BigDecimal amount = new BigDecimal("30.00");
        String idempotencyKey = "concurrent-test-" + suffix;

        // 4. Prepara as duas threads para iniciar juntas.
        CountDownLatch startSignal = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Transfer> firstRequest = executor.submit(() -> {
                assertTrue(startSignal.await(10, TimeUnit.SECONDS));

                return transferService.initiateTransfer(
                        source.getId(),
                        destination.getId(),
                        amount,
                        idempotencyKey
                );
            });

            Future<Transfer> secondRequest = executor.submit(() -> {
                assertTrue(startSignal.await(10, TimeUnit.SECONDS));

                return transferService.initiateTransfer(
                        source.getId(),
                        destination.getId(),
                        amount,
                        idempotencyKey
                );
            });

            // Libera as duas requisições simultaneamente.
            startSignal.countDown();

            Transfer firstTransfer = firstRequest.get(30, TimeUnit.SECONDS);
            Transfer secondTransfer = secondRequest.get(30, TimeUnit.SECONDS);

            // 5. Ambas devem retornar a mesma transferência.
            assertNotNull(firstTransfer.getId());

            assertEquals(
                    firstTransfer.getId(),
                    secondTransfer.getId(),
                    "As duas requisições devem retornar a mesma transferência"
            );

        } finally {
            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(10, TimeUnit.SECONDS),
                    "As threads de execução devem ser encerradas"
            );
        }

        // 6. Confirma que existe apenas uma transferência.
        assertEquals(1, transferRepository.count());

        // 7. Confirma que o saldo foi reservado somente uma vez.
        AccountBalance balanceAfterRequests =
                accountBalanceRepository.findById(source.getId())
                        .orElseThrow();

        assertEquals(
                0,
                balanceAfterRequests.getAvailableBalance()
                        .compareTo(new BigDecimal("70.00"))
        );

        assertEquals(
                0,
                balanceAfterRequests.getReservedBalance()
                        .compareTo(new BigDecimal("30.00"))
        );

        // 8. Confirma que existe apenas um evento real na Outbox.
        assertEquals(
                1,
                outboxEventRepository.count(),
                "Deve existir apenas um evento na Outbox"
        );
    }
}
