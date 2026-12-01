
package br.com.davi.motortransferencias.domain.outbox;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Testcontainers
class OutboxEventConcurrencyTest {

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

        // Garante conexões simultâneas para as duas transações.
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "2");
        registry.add("spring.datasource.hikari.connection-timeout", () -> "5000");
    }

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void shouldSkipEventsLockedByAnotherTransaction() throws Exception {

        // Cria três eventos disponíveis para processamento.
        OutboxEvent event1 = outboxEventRepository.save(
                new OutboxEvent(
                        "TRANSFER",
                        "101",
                        "TRANSFER_REQUESTED",
                        "{\"transferId\":101}"
                )
        );

        OutboxEvent event2 = outboxEventRepository.save(
                new OutboxEvent(
                        "TRANSFER",
                        "102",
                        "TRANSFER_REQUESTED",
                        "{\"transferId\":102}"
                )
        );

        OutboxEvent event3 = outboxEventRepository.save(
                new OutboxEvent(
                        "TRANSFER",
                        "103",
                        "TRANSFER_REQUESTED",
                        "{\"transferId\":103}"
                )
        );

        outboxEventRepository.flush();

        CountDownLatch firstTransactionLocked = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            // Thread A: seleciona e bloqueia os dois primeiros eventos.
            Future<List<Long>> firstSelection = executor.submit(() ->
                    transactionTemplate.execute(status -> {

                        List<OutboxEvent> events =
                                outboxEventRepository.findPendingEventsToProcess(
                                        OffsetDateTime.now(),
                                        2
                                );

                        firstTransactionLocked.countDown();

                        try {
                            if (!releaseFirstTransaction.await(60, TimeUnit.SECONDS)) {
                                throw new IllegalStateException(
                                        "Timeout aguardando liberação da primeira transação"
                                );
                            }
                        } catch (InterruptedException exception) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(exception);
                        }

                        return events.stream()
                                .map(OutboxEvent::getId)
                                .toList();
                    })
            );

            assertTrue(
                    firstTransactionLocked.await(20, TimeUnit.SECONDS),
                    "A primeira transação deveria bloquear os eventos"
            );

            // Thread B: tenta selecionar eventos enquanto A mantém os locks.
            Future<List<Long>> secondSelection = executor.submit(() -> {

                return transactionTemplate.execute(status -> {

                    List<OutboxEvent> events =
                            outboxEventRepository.findPendingEventsToProcess(
                                    OffsetDateTime.now(),
                                    2
                            );

                    return events.stream()
                            .map(OutboxEvent::getId)
                            .toList();
                });
            });

            // A segunda consulta precisa terminar sem esperar a primeira.
            List<Long> secondIds = secondSelection.get(20, TimeUnit.SECONDS);

            assertEquals(
                    1,
                    secondIds.size(),
                    "A segunda transação deveria encontrar somente o terceiro evento"
            );

            assertTrue(
                    secondIds.contains(event3.getId()),
                    "O terceiro evento deveria estar disponível para a segunda transação"
            );

            // Libera a primeira transação e verifica seus resultados.
            releaseFirstTransaction.countDown();

            List<Long> firstIds = firstSelection.get(20, TimeUnit.SECONDS);

            assertEquals(2, firstIds.size());
            assertTrue(firstIds.contains(event1.getId()));
            assertTrue(firstIds.contains(event2.getId()));

        } finally {
            releaseFirstTransaction.countDown();
            executor.shutdownNow();
        }
    }
}
