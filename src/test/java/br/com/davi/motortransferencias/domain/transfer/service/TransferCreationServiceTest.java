
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.AccountStatus;
import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.outbox.service.OutboxEventService;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.service.TransferCreationService;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferCreationServiceTest {

    private static final Long SOURCE_ACCOUNT_ID = 1L;
    private static final Long DESTINATION_ACCOUNT_ID = 2L;
    private static final String IDEMPOTENCY_KEY = "transfer-test-001";

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private AccountBalanceService accountBalanceService;

    @Mock
    private TransferRepository transferRepository;

    @Mock
    private OutboxEventService outboxEventService;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private TransferCreationService transferCreationService;

    private Account sourceAccount;
    private Account destinationAccount;

    @BeforeEach
    void setUp() {
        sourceAccount = new Account("300001", "Davi");
        destinationAccount = new Account("300002", "Junior");

        ReflectionTestUtils.setField(sourceAccount, "id", SOURCE_ACCOUNT_ID);
        ReflectionTestUtils.setField(destinationAccount, "id", DESTINATION_ACCOUNT_ID);
    }

    @Test
    void shouldCreateTransferSuccessfully() throws Exception {
        BigDecimal amount = new BigDecimal("250.00");

        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.of(destinationAccount));

        when(transferRepository.save(any(Transfer.class)))
                .thenAnswer(invocation -> {
                    Transfer transfer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(transfer, "id", 100L);
                    return transfer;
                });

        when(objectMapper.writeValueAsString(any()))
                .thenReturn("""
                        {
                          "sourceAccountId": 1,
                          "destinationAccountId": 2,
                          "amount": 250.00
                        }
                        """);

        Transfer result = transferCreationService.create(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        );

        assertNotNull(result);
        assertEquals(100L, result.getId());
        assertEquals(TransferStatus.PENDING, result.getStatus());
        assertEquals(0, amount.compareTo(result.getAmount()));
        assertEquals(IDEMPOTENCY_KEY, result.getIdempotencyKey());

        verify(accountBalanceService).reserve(SOURCE_ACCOUNT_ID, amount);
        verify(transferRepository).save(any(Transfer.class));

        verify(outboxEventService).createEvent(
                eq("TRANSFER"),
                eq("100"),
                eq("TRANSFER_REQUESTED"),
                anyString()
        );
    }

    @Test
    void shouldRejectWhenSourceAccountDoesNotExist() {
        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () ->
                transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );

        verify(accountRepository).findById(SOURCE_ACCOUNT_ID);
        verify(accountRepository, never()).findById(DESTINATION_ACCOUNT_ID);
        verifyNoInteractions(accountBalanceService, transferRepository, outboxEventService);
    }

    @Test
    void shouldRejectWhenDestinationAccountDoesNotExist() {
        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () ->
                transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository, outboxEventService);
    }

    @Test
    void shouldRejectBlockedSourceAccount() {
        Account blockedAccount = mock(Account.class);

        when(blockedAccount.getStatus()).thenReturn(AccountStatus.BLOCKED);

        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(blockedAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.of(destinationAccount));

        assertThrows(IllegalStateException.class, () ->
                transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository, outboxEventService);
    }

    @Test
    void shouldRejectClosedDestinationAccount() {
        Account closedAccount = mock(Account.class);

        when(closedAccount.getStatus()).thenReturn(AccountStatus.CLOSED);

        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.of(closedAccount));

        assertThrows(IllegalStateException.class, () ->
                transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );

        verifyNoInteractions(accountBalanceService, transferRepository, outboxEventService);
    }

    @Test
    void shouldNotSaveTransferWhenReservationFails() {
        BigDecimal amount = new BigDecimal("500.00");

        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.of(destinationAccount));

        doThrow(new IllegalArgumentException("Insufficient available balance"))
                .when(accountBalanceService)
                .reserve(SOURCE_ACCOUNT_ID, amount);

        assertThrows(IllegalArgumentException.class, () ->
                transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        amount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(accountBalanceService).reserve(SOURCE_ACCOUNT_ID, amount);
        verify(transferRepository, never()).save(any(Transfer.class));
        verifyNoInteractions(outboxEventService);
    }

    @Test
    void shouldPropagateExceptionWhenTransferSaveFails() {
        BigDecimal amount = new BigDecimal("250.00");

        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.of(destinationAccount));

        when(transferRepository.save(any(Transfer.class)))
                .thenThrow(new IllegalStateException("Database unavailable"));

        assertThrows(IllegalStateException.class, () ->
                transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        amount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(accountBalanceService).reserve(SOURCE_ACCOUNT_ID, amount);
        verify(transferRepository).save(any(Transfer.class));
        verifyNoInteractions(outboxEventService);
    }

    @Test
    void shouldPropagateExceptionWhenOutboxCreationFails() throws Exception {
        BigDecimal amount = new BigDecimal("250.00");

        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.of(destinationAccount));

        when(transferRepository.save(any(Transfer.class)))
                .thenAnswer(invocation -> {
                    Transfer transfer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(transfer, "id", 100L);
                    return transfer;
                });

        when(objectMapper.writeValueAsString(any()))
                .thenReturn("{\"sourceAccountId\":1}");

        doThrow(new IllegalStateException("Database unavailable"))
                .when(outboxEventService)
                .createEvent(anyString(), anyString(), anyString(), anyString());

        assertThrows(IllegalStateException.class, () ->
                transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        amount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(accountBalanceService).reserve(SOURCE_ACCOUNT_ID, amount);
        verify(transferRepository).save(any(Transfer.class));
        verify(outboxEventService).createEvent(
                eq("TRANSFER"),
                eq("100"),
                eq("TRANSFER_REQUESTED"),
                anyString()
        );
    }

    @Test
    void shouldThrowIllegalStateExceptionWhenEventSerializationFails() throws Exception {
        BigDecimal amount = new BigDecimal("250.00");

        when(accountRepository.findById(SOURCE_ACCOUNT_ID))
                .thenReturn(Optional.of(sourceAccount));

        when(accountRepository.findById(DESTINATION_ACCOUNT_ID))
                .thenReturn(Optional.of(destinationAccount));

        when(transferRepository.save(any(Transfer.class)))
                .thenAnswer(invocation -> {
                    Transfer transfer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(transfer, "id", 100L);
                    return transfer;
                });

        when(objectMapper.writeValueAsString(any()))
                .thenThrow(mock(JacksonException.class));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> transferCreationService.create(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        amount,
                        IDEMPOTENCY_KEY
                )
        );

        assertEquals(
                "Não foi possível serializar o evento da transferência",
                exception.getMessage()
        );

        verify(accountBalanceService).reserve(SOURCE_ACCOUNT_ID, amount);
        verify(transferRepository).save(any(Transfer.class));
        verifyNoInteractions(outboxEventService);
    }
}
