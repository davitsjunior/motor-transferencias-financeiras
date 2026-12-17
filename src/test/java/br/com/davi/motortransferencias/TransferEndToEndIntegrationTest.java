
package br.com.davi.motortransferencias;

import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.ledger.repository.LedgerEntryRepository;
import br.com.davi.motortransferencias.domain.messaging.repository.OrphanEventRepository;
import br.com.davi.motortransferencias.domain.messaging.repository.ProcessedEventRepository;
import br.com.davi.motortransferencias.domain.outbox.OutboxEventStatus;
import br.com.davi.motortransferencias.domain.outbox.repository.OutboxEventRepository;
import br.com.davi.motortransferencias.domain.transfer.TransferStatus;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import br.com.davi.motortransferencias.infrastructure.messaging.kafka.TransferRequestedKafkaListener;
import br.com.davi.motortransferencias.infrastructure.messaging.service.OutboxPublisherService;
import com.jayway.jsonpath.JsonPath;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "app.outbox.publisher.initial-delay-ms=3600000"
})
@AutoConfigureMockMvc
@Testcontainers
class TransferEndToEndIntegrationTest {

    private static final String TRANSFER_TOPIC = "transfer.requested";
    private static final String DLT_TOPIC = "transfer.requested.dlt";
    private static final String INVALID_DLT_TOPIC = "transfer.requested.dlt.invalid";

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:17")
                    .withDatabaseName("motor_transferencias_test")
                    .withUsername("test")
                    .withPassword("test");

    @Container
    static final KafkaContainer kafka =
            new KafkaContainer(
                    DockerImageName.parse("apache/kafka:4.1.1")
            );

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add(
                "spring.kafka.bootstrap-servers",
                kafka::getBootstrapServers
        );
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxPublisherService outboxPublisherService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    AccountRepository accountRepository;

    @Autowired
    AccountBalanceRepository accountBalanceRepository;

    @Autowired
    LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private OrphanEventRepository orphanEventRepository;

    @Autowired
    private MeterRegistry meterRegistry;

    @MockitoSpyBean
    private TransferRequestedKafkaListener transferRequestedKafkaListener;

    @BeforeEach
    void prepareKafka() throws Exception {

        clearInvocations(transferRequestedKafkaListener);

        ledgerEntryRepository.deleteAll();
        processedEventRepository.deleteAll();
        orphanEventRepository.deleteAll();
        outboxEventRepository.deleteAll();
        transferRepository.deleteAll();
        accountBalanceRepository.deleteAll();
        accountRepository.deleteAll();

        // Cria os tópicos necessários, caso ainda não existam.
        try (AdminClient admin = AdminClient.create(
                Map.of(
                        "bootstrap.servers",
                        kafka.getBootstrapServers()
                )
        )) {
            var existingTopics = admin.listTopics()
                    .names()
                    .get(10, TimeUnit.SECONDS);

            var topicsToCreate = new ArrayList<NewTopic>();

            if (!existingTopics.contains(TRANSFER_TOPIC)) {
                topicsToCreate.add(
                        new NewTopic(TRANSFER_TOPIC, 1, (short) 1)
                );
            }

            if (!existingTopics.contains(DLT_TOPIC)) {
                topicsToCreate.add(
                        new NewTopic(DLT_TOPIC, 1, (short) 1)
                );
            }

            if (!existingTopics.contains(INVALID_DLT_TOPIC)) {
                topicsToCreate.add(
                        new NewTopic(INVALID_DLT_TOPIC, 1, (short) 1)
                );
            }

            if (!topicsToCreate.isEmpty()) {
                try {
                    admin.createTopics(topicsToCreate)
                            .all()
                            .get(10, TimeUnit.SECONDS);

                } catch (ExecutionException exception) {
                    if (!(exception.getCause() instanceof TopicExistsException)) {
                        throw exception;
                    }
                }
            }
        }

        // Inicia os consumidores Kafka.
        listenerRegistry.getListenerContainers()
                .forEach(container -> {
                    if (!container.isRunning()) {
                        container.start();
                    }
                });
    }

    @AfterEach
    void stopKafkaListeners() {
        listenerRegistry.getListenerContainers()
                .forEach(container -> {
                    if (container.isRunning()) {
                        container.stop();
                    }
                });
    }

    @Test
    void shouldPublishTransferEventFromOutboxToKafka() throws Exception {

        // Arrange: cria as contas pela API.
        Long sourceId = createAccount(
                "900001",
                "Conta Origem"
        );

        Long destinationId = createAccount(
                "900002",
                "Conta Destino"
        );

        // Deposita R$ 500,00 na conta de origem.
        deposit(sourceId, "500.00");

        // Solicita transferência de R$ 100,00.
        Long transferId = initiateTransfer(
                sourceId,
                destinationId,
                "100.00",
                "e2e-transfer-001"
        );

        // Verifica o registro do evento no Outbox.
        var events = outboxEventRepository.findAll();

        assertEquals(1, events.size());

        var event = events.get(0);

        assertEquals(
                OutboxEventStatus.PENDING,
                event.getStatus()
        );

        assertEquals(
                "TRANSFER_REQUESTED",
                event.getEventType()
        );

        // Act: executa o publicador real do Outbox.
        outboxPublisherService.publishPendingEvents();

        // Assert: aguarda o consumidor concluir a liquidação.
        await()
                .atMost(30, TimeUnit.SECONDS)
                .untilAsserted(() -> {

                    var transfer = transferRepository
                            .findById(transferId)
                            .orElseThrow();

                    assertEquals(
                            TransferStatus.COMPLETED,
                            transfer.getStatus()
                    );

                    var publishedEvent = outboxEventRepository
                            .findByEventId(event.getEventId())
                            .orElseThrow();

                    assertEquals(
                            OutboxEventStatus.PUBLISHED,
                            publishedEvent.getStatus()
                    );

                    assertTrue(
                            processedEventRepository.existsByEventId(
                                    event.getEventId()
                            )
                    );
                });

        // Verifica os saldos diretamente no PostgreSQL.
        BigDecimal sourceAvailable = jdbcTemplate.queryForObject(
                """
                SELECT available_balance
                FROM account_balances
                WHERE account_id = ?
                """,
                BigDecimal.class,
                sourceId
        );

        BigDecimal sourceReserved = jdbcTemplate.queryForObject(
                """
                SELECT reserved_balance
                FROM account_balances
                WHERE account_id = ?
                """,
                BigDecimal.class,
                sourceId
        );

        BigDecimal destinationAvailable = jdbcTemplate.queryForObject(
                """
                SELECT available_balance
                FROM account_balances
                WHERE account_id = ?
                """,
                BigDecimal.class,
                destinationId
        );

        assertEquals(
                0,
                new BigDecimal("400.00").compareTo(sourceAvailable)
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(sourceReserved)
        );

        assertEquals(
                0,
                new BigDecimal("100.00").compareTo(destinationAvailable)
        );

        // Verifica as partidas dobradas.
        Integer ledgerEntries = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM ledger_entries
                WHERE transfer_id = ?
                """,
                Integer.class,
                transferId
        );

        BigDecimal totalDebit = jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(SUM(amount), 0)
                FROM ledger_entries
                WHERE transfer_id = ?
                  AND type = 'DEBIT'
                """,
                BigDecimal.class,
                transferId
        );

        BigDecimal totalCredit = jdbcTemplate.queryForObject(
                """
                SELECT COALESCE(SUM(amount), 0)
                FROM ledger_entries
                WHERE transfer_id = ?
                  AND type = 'CREDIT'
                """,
                BigDecimal.class,
                transferId
        );

        assertEquals(2, ledgerEntries);

        assertEquals(
                0,
                new BigDecimal("100.00").compareTo(totalDebit)
        );

        assertEquals(
                0,
                new BigDecimal("100.00").compareTo(totalCredit)
        );
    }

    @Test
    void shouldSendMessageToDltAfterExhaustingRetries() throws Exception {

        double failedBefore = meterRegistry
                .counter("transfers.failed")
                .count();

        // Arrange: cria as contas pela API.
        Long sourceId = createAccount(
                "900003",
                "Conta Origem Retry"
        );

        Long destinationId = createAccount(
                "900004",
                "Conta Destino Retry"
        );

        deposit(sourceId, "500.00");

        // Solicita transferência de R$ 100,00.
        Long transferId = initiateTransfer(
                sourceId,
                destinationId,
                "100.00",
                "e2e-transfer-retry-001"
        );

        var event = outboxEventRepository.findAll()
                .stream()
                .filter(e -> e.getAggregateId().equals(
                        transferId.toString()
                ))
                .findFirst()
                .orElseThrow();

        // Provoca uma falha recuperável na liquidação.
        // A conta continua existindo, mas seu registro de saldo é removido.
        int deletedRows = jdbcTemplate.update(
                """
                DELETE FROM account_balances
                WHERE account_id = ?
                """,
                destinationId
        );

        assertEquals(1, deletedRows);

        // Act: publica o evento no Kafka.
        outboxPublisherService.publishPendingEvents();

        ConsumerRecord<String, String> dltRecord =
                consumeDltMessage(event.getEventId().toString());

        verify(transferRequestedKafkaListener, times(4))
                .onMessage(
                        anyString(),
                        any(Acknowledgment.class)
                );

        var originalTopicHeader = dltRecord.headers()
                .lastHeader(KafkaHeaders.DLT_ORIGINAL_TOPIC);

        var exceptionClassHeader = dltRecord.headers()
                .lastHeader(KafkaHeaders.DLT_EXCEPTION_FQCN);

        assertTrue(
                originalTopicHeader != null,
                "O DLT deve informar o tópico original"
        );

        assertTrue(
                exceptionClassHeader != null,
                "O DLT deve informar a classe da exceção original"
        );

        String originalTopic = new String(
                originalTopicHeader.value(),
                StandardCharsets.UTF_8
        );

        String exceptionClass = new String(
                exceptionClassHeader.value(),
                StandardCharsets.UTF_8
        );

        assertEquals(
                "org.springframework.kafka.listener.ListenerExecutionFailedException",
                exceptionClass,
                "A DLT deve registrar a exceção de execução do listener"
        );

        System.out.println("DLT - Tópico original: " + originalTopic);
        System.out.println("DLT - Classe da exceção: " + exceptionClass);

        assertEquals(TRANSFER_TOPIC, originalTopic);

        // Assert: confirma que a mensagem encaminhada é a esperada.
        assertTrue(
                dltRecord.value().contains(event.getEventId().toString()),
                "O DLT deve conter o ID do evento original"
        );

        // Aguarda o consumidor da DLT concluir o tratamento da falha.
        await()
                .atMost(30, TimeUnit.SECONDS)
                .untilAsserted(() -> {

                    assertEquals(
                            failedBefore + 1,
                            meterRegistry.counter("transfers.failed").count(),
                            0.0,
                            "A métrica deve ser incrementada após a falha permanente"
                    );

                    var transfer = transferRepository
                            .findById(transferId)
                            .orElseThrow();

                    assertEquals(
                            TransferStatus.FAILED,
                            transfer.getStatus()
                    );

                    assertTrue(
                            processedEventRepository.existsByEventId(
                                    event.getEventId()
                            )
                    );

                    BigDecimal reservedBalance = jdbcTemplate.queryForObject(
                            """
                            SELECT reserved_balance
                            FROM account_balances
                            WHERE account_id = ?
                            """,
                            BigDecimal.class,
                            sourceId
                    );

                    assertEquals(
                            0,
                            BigDecimal.ZERO.compareTo(reservedBalance)
                    );
                });

        // A reserva da origem deve estar totalmente liberada.
        BigDecimal sourceAvailable = jdbcTemplate.queryForObject(
                """
                SELECT available_balance
                FROM account_balances
                WHERE account_id = ?
                """,
                BigDecimal.class,
                sourceId
        );

        BigDecimal sourceReserved = jdbcTemplate.queryForObject(
                """
                SELECT reserved_balance
                FROM account_balances
                WHERE account_id = ?
                """,
                BigDecimal.class,
                sourceId
        );

        assertEquals(
                0,
                new BigDecimal("500.00").compareTo(sourceAvailable)
        );

        assertEquals(
                0,
                BigDecimal.ZERO.compareTo(sourceReserved)
        );

        // Nenhum lançamento contábil pode ter sido persistido.
        Integer ledgerEntries = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM ledger_entries
                WHERE transfer_id = ?
                """,
                Integer.class,
                transferId
        );

        assertEquals(0, ledgerEntries);

        // O evento deve ser marcado como processado após a recuperação permanente.
        assertTrue(
                processedEventRepository.existsByEventId(
                        event.getEventId()
                )
        );
    }

    private ConsumerRecord<String, String> consumeDltMessage(String expectedEventId) {

        Properties properties = new Properties();

        properties.put(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafka.getBootstrapServers()
        );

        properties.put(
                ConsumerConfig.GROUP_ID_CONFIG,
                "e2e-dlt-test-" + System.nanoTime()
        );

        properties.put(
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class.getName()
        );

        properties.put(
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class.getName()
        );

        properties.put(
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest"
        );

        try (KafkaConsumer<String, String> consumer =
                     new KafkaConsumer<>(properties)) {

            consumer.subscribe(List.of(DLT_TOPIC));

            long deadline = System.currentTimeMillis() + 30_000;

            while (System.currentTimeMillis() < deadline) {

                var records = consumer.poll(Duration.ofMillis(500));

                for (ConsumerRecord<String, String> record : records) {
                    if (record.value().contains(expectedEventId)) {
                        return record;
                    }
                }
            }

            throw new AssertionError(
                    "Nenhuma mensagem correspondente ao evento "
                            + expectedEventId + " foi recebida na DLT"
            );
        }
    }

    private Long createAccount(
            String accountNumber,
            String holderName
    ) throws Exception {

        MvcResult result = mockMvc.perform(
                        post("/api/v1/accounts")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "accountNumber": "%s",
                                            "holderName": "%s"
                                        }
                                        """.formatted(
                                        accountNumber,
                                        holderName
                                ))
                )
                .andExpect(status().isCreated())
                .andReturn();

        return ((Number) JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.id"
        )).longValue();
    }

    private void deposit(
            Long accountId,
            String amount
    ) throws Exception {

        mockMvc.perform(
                        post("/api/v1/accounts/{id}/deposits", accountId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "amount": %s
                                        }
                                        """.formatted(amount))
                )
                .andExpect(status().isNoContent());
    }

    private Long initiateTransfer(
            Long sourceAccountId,
            Long destinationAccountId,
            String amount,
            String idempotencyKey
    ) throws Exception {

        MvcResult result = mockMvc.perform(
                        post("/api/v1/transfers")
                                .header(
                                        "Idempotency-Key",
                                        idempotencyKey
                                )
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "sourceAccountId": %d,
                                            "destinationAccountId": %d,
                                            "amount": %s
                                        }
                                        """.formatted(
                                        sourceAccountId,
                                        destinationAccountId,
                                        amount
                                ))
                )
                .andExpect(status().isCreated())
                .andReturn();

        return ((Number) JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.id"
        )).longValue();
    }
}
