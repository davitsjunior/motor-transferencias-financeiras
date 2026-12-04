
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.exception.IdempotencyConflictException;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import br.com.davi.motortransferencias.domain.transfer.service.TransferCreationService;
import br.com.davi.motortransferencias.domain.transfer.service.TransferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final Long SOURCE_ACCOUNT_ID = 1L;
    private static final Long DESTINATION_ACCOUNT_ID = 2L;
    private static final String IDEMPOTENCY_KEY = "transfer-test-001";

    @Mock
    private TransferRepository transferRepository;

    @Mock
    private TransferCreationService transferCreationService;

    @InjectMocks
    private TransferService transferService;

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
    void shouldCreateTransferWhenIdempotencyKeyDoesNotExist() {
        BigDecimal amount = new BigDecimal("250.00");

        Transfer createdTransfer = new Transfer(
                sourceAccount,
                destinationAccount,
                amount,
                IDEMPOTENCY_KEY
        );

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.empty());

        when(transferCreationService.create(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        )).thenReturn(createdTransfer);

        Transfer result = transferService.initiateTransfer(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        );

        assertSame(createdTransfer, result);

        verify(transferRepository).findByIdempotencyKey(IDEMPOTENCY_KEY);

        verify(transferCreationService).create(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        );

        verifyNoMoreInteractions(transferRepository, transferCreationService);
    }

    @Test
    void shouldReturnExistingTransferWhenSameIdempotencyKeyAndSameData() {
        BigDecimal amount = new BigDecimal("250.00");

        Transfer existingTransfer = new Transfer(
                sourceAccount,
                destinationAccount,
                amount,
                IDEMPOTENCY_KEY
        );

        ReflectionTestUtils.setField(existingTransfer, "id", 100L);

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(existingTransfer));

        Transfer result = transferService.initiateTransfer(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        );

        assertSame(existingTransfer, result);
        assertEquals(100L, result.getId());

        verify(transferRepository).findByIdempotencyKey(IDEMPOTENCY_KEY);
        verifyNoInteractions(transferCreationService);
    }

    @Test
    void shouldThrowConflictWhenSameIdempotencyKeyHasDifferentAmount() {
        BigDecimal originalAmount = new BigDecimal("250.00");
        BigDecimal differentAmount = new BigDecimal("300.00");

        Transfer existingTransfer = new Transfer(
                sourceAccount,
                destinationAccount,
                originalAmount,
                IDEMPOTENCY_KEY
        );

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(existingTransfer));

        assertThrows(
                IdempotencyConflictException.class,
                () -> transferService.initiateTransfer(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        differentAmount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(transferRepository).findByIdempotencyKey(IDEMPOTENCY_KEY);
        verifyNoInteractions(transferCreationService);
    }

    @Test
    void shouldThrowConflictWhenSameIdempotencyKeyHasDifferentSourceAccount() {
        BigDecimal amount = new BigDecimal("250.00");

        Transfer existingTransfer = new Transfer(
                sourceAccount,
                destinationAccount,
                amount,
                IDEMPOTENCY_KEY
        );

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(existingTransfer));

        assertThrows(
                IdempotencyConflictException.class,
                () -> transferService.initiateTransfer(
                        3L,
                        DESTINATION_ACCOUNT_ID,
                        amount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(transferRepository).findByIdempotencyKey(IDEMPOTENCY_KEY);
        verifyNoInteractions(transferCreationService);
    }

    @Test
    void shouldThrowConflictWhenSameIdempotencyKeyHasDifferentDestinationAccount() {
        BigDecimal amount = new BigDecimal("250.00");

        Transfer existingTransfer = new Transfer(
                sourceAccount,
                destinationAccount,
                amount,
                IDEMPOTENCY_KEY
        );

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.of(existingTransfer));

        assertThrows(
                IdempotencyConflictException.class,
                () -> transferService.initiateTransfer(
                        SOURCE_ACCOUNT_ID,
                        3L,
                        amount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(transferRepository).findByIdempotencyKey(IDEMPOTENCY_KEY);
        verifyNoInteractions(transferCreationService);
    }

    @Test
    void shouldReturnExistingTransferWhenConcurrentRequestWins() {
        BigDecimal amount = new BigDecimal("250.00");

        Transfer concurrentTransfer = new Transfer(
                sourceAccount,
                destinationAccount,
                amount,
                IDEMPOTENCY_KEY
        );

        ReflectionTestUtils.setField(concurrentTransfer, "id", 200L);

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(concurrentTransfer));

        when(transferCreationService.create(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        )).thenThrow(new DataIntegrityViolationException("Unique constraint violation"));

        Transfer result = transferService.initiateTransfer(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        );

        assertSame(concurrentTransfer, result);
        assertEquals(200L, result.getId());

        verify(transferRepository, times(2))
                .findByIdempotencyKey(IDEMPOTENCY_KEY);

        verify(transferCreationService).create(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        );
    }

    @Test
    void shouldThrowConflictWhenConcurrentRequestUsesSameKeyWithDifferentData() {
        BigDecimal requestedAmount = new BigDecimal("300.00");
        BigDecimal concurrentAmount = new BigDecimal("250.00");

        Transfer concurrentTransfer = new Transfer(
                sourceAccount,
                destinationAccount,
                concurrentAmount,
                IDEMPOTENCY_KEY
        );

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(concurrentTransfer));

        when(transferCreationService.create(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                requestedAmount,
                IDEMPOTENCY_KEY
        )).thenThrow(new DataIntegrityViolationException("Unique constraint violation"));

        assertThrows(
                IdempotencyConflictException.class,
                () -> transferService.initiateTransfer(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        requestedAmount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(transferRepository, times(2))
                .findByIdempotencyKey(IDEMPOTENCY_KEY);
    }

    @Test
    void shouldPropagateDataIntegrityViolationWhenNoConcurrentTransferExists() {
        BigDecimal amount = new BigDecimal("250.00");

        when(transferRepository.findByIdempotencyKey(IDEMPOTENCY_KEY))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.empty());

        when(transferCreationService.create(
                SOURCE_ACCOUNT_ID,
                DESTINATION_ACCOUNT_ID,
                amount,
                IDEMPOTENCY_KEY
        )).thenThrow(new DataIntegrityViolationException("Another integrity violation"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> transferService.initiateTransfer(
                        SOURCE_ACCOUNT_ID,
                        DESTINATION_ACCOUNT_ID,
                        amount,
                        IDEMPOTENCY_KEY
                )
        );

        verify(transferRepository, times(2))
                .findByIdempotencyKey(IDEMPOTENCY_KEY);
    }
}
