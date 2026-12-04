
package br.com.davi.motortransferencias.domain.outbox;

import br.com.davi.motortransferencias.domain.outbox.entity.OutboxEvent;
import br.com.davi.motortransferencias.domain.outbox.repository.OutboxEventRepository;
import br.com.davi.motortransferencias.domain.outbox.service.OutboxEventService;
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

import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class OutboxEventConcurrencyTest {

    @Autowired
    private OutboxEventService outboxEventService;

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

    @BeforeEach
    void cleanDatabase() {
        outboxEventRepository.deleteAll();
    }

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
                                outboxEventRepository.findEventsToProcess(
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
                            outboxEventRepository.findEventsToProcess(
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

    @Test
    void shouldPreventConcurrentFailureRegistration() throws Exception {

        OutboxEvent event = outboxEventRepository.save(
                new OutboxEvent(
                        "TRANSFER",
                        "201",
                        "TRANSFER_REQUESTED",
                        "{\"transferId\":201}"
                )
        );

        outboxEventRepository.flush();

        CountDownLatch firstTransactionLocked = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);
        CountDownLatch secondTransactionStarted = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        try {
            // Thread A: adquire o bloqueio pessimista e mantém a transação aberta.
            Future<?> firstTransaction = executor.submit(() ->
                    transactionTemplate.execute(status -> {

                        OutboxEvent lockedEvent = outboxEventRepository
                                .findByEventIdForUpdate(event.getEventId())
                                .orElseThrow();

                        lockedEvent.markAsProcessing(
                                OffsetDateTime.now().plusSeconds(60)
                        );

                        firstTransactionLocked.countDown();

                        try {
                            if (!releaseFirstTransaction.await(20, TimeUnit.SECONDS)) {
                                throw new IllegalStateException(
                                        "Timeout aguardando liberação da primeira transação"
                                );
                            }
                        } catch (InterruptedException exception) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(exception);
                        }

                        lockedEvent.registerFailure(
                                "Primeira falha registrada",
                                3,
                                OffsetDateTime.now().plusSeconds(10)
                        );

                        return null;
                    })
            );

            assertTrue(
                    firstTransactionLocked.await(10, TimeUnit.SECONDS),
                    "A primeira transação deveria adquirir o bloqueio"
            );

            // Thread B: tenta registrar uma falha no mesmo evento.
            Future<?> secondTransaction = executor.submit(() -> {
                secondTransactionStarted.countDown();

                outboxEventService.registerFailure(
                        event.getEventId(),
                        "Erro simulado de processamento",
                        3
                );

                return null;
            });

            assertTrue(
                    secondTransactionStarted.await(10, TimeUnit.SECONDS),
                    "A segunda transação deveria iniciar"
            );

            // A segunda transação não deve concluir enquanto a primeira mantém o lock.
            assertThrows(
                    TimeoutException.class,
                    () -> secondTransaction.get(300, TimeUnit.MILLISECONDS),
                    "A segunda transação deveria aguardar a liberação do bloqueio"
            );

            // Libera a primeira transação.
            releaseFirstTransaction.countDown();

            firstTransaction.get(10, TimeUnit.SECONDS);

            // A segunda transação deve falhar porque o evento já não está PROCESSING.
            ExecutionException exception = assertThrows(
                    ExecutionException.class,
                    () -> secondTransaction.get(10, TimeUnit.SECONDS)
            );

            assertInstanceOf(
                    IllegalStateException.class,
                    exception.getCause()
            );

            // Consulta novamente o evento para validar o estado persistido.
            OutboxEvent persistedEvent = outboxEventRepository
                    .findByEventId(event.getEventId())
                    .orElseThrow();

            assertEquals(OutboxEventStatus.PENDING, persistedEvent.getStatus());

            assertEquals(
                    1,
                    persistedEvent.getAttempts(),
                    "Apenas uma falha deveria ter sido registrada"
            );

            assertEquals(
                    "Primeira falha registrada",
                    persistedEvent.getLastError()
            );

            assertNull(
                    persistedEvent.getLockedUntil(),
                    "O bloqueio deveria ter sido liberado"
            );

            assertNull(
                    persistedEvent.getPublishedAt()
            );

        } finally {
            releaseFirstTransaction.countDown();
            executor.shutdownNow();
        }



    }
}
