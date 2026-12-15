
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TransferTest {

    private static final String IDEMPOTENCY_KEY = "transfer-test-001";

    private Account sourceAccount;
    private Account destinationAccount;

    @BeforeEach
    void setUp() {
        sourceAccount = new Account("100001", "Davi");
        destinationAccount = new Account("100002", "Junior");
    }

    @Test
    void shouldCreateTransferWithPendingStatus() {
        Transfer transfer = createTransfer();

        assertEquals(TransferStatus.PENDING, transfer.getStatus());
        assertEquals(0, new BigDecimal("100.00").compareTo(transfer.getAmount()));
        assertEquals(IDEMPOTENCY_KEY, transfer.getIdempotencyKey());
        assertNotNull(transfer.getCreatedAt());
        assertNotNull(transfer.getUpdatedAt());
    }

    @Test
    void shouldRejectNullSourceAccount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        null,
                        destinationAccount,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectNullDestinationAccount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        null,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectSameSourceAndDestinationAccount() {
        Account account = new Account("100003", "João");

        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        account,
                        account,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectDifferentObjectsRepresentingSameAccount() {
        Account source = new Account("100003", "João");
        Account destination = new Account("100004", "Maria");

        ReflectionTestUtils.setField(source, "id", 10L);
        ReflectionTestUtils.setField(destination, "id", 10L);

        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        source,
                        destination,
                        new BigDecimal("100.00"),
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectNullAmount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        destinationAccount,
                        null,
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectZeroAmount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        destinationAccount,
                        BigDecimal.ZERO,
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectNegativeAmount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        destinationAccount,
                        new BigDecimal("-10.00"),
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectAmountWithMoreThanTwoDecimalPlaces() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        destinationAccount,
                        new BigDecimal("10.999"),
                        IDEMPOTENCY_KEY
                )
        );
    }

    @Test
    void shouldRejectNullIdempotencyKey() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        destinationAccount,
                        new BigDecimal("100.00"),
                        null
                )
        );
    }

    @Test
    void shouldRejectBlankIdempotencyKey() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        destinationAccount,
                        new BigDecimal("100.00"),
                        "   "
                )
        );
    }

    @Test
    void shouldRejectIdempotencyKeyLongerThan100Characters() {
        String longKey = "a".repeat(101);

        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(
                        sourceAccount,
                        destinationAccount,
                        new BigDecimal("100.00"),
                        longKey
                )
        );
    }

    @Test
    void shouldMoveFromPendingToProcessing() {
        Transfer transfer = createTransfer();

        transfer.markAsProcessing();

        assertEquals(TransferStatus.PROCESSING, transfer.getStatus());
    }

    @Test
    void shouldMoveFromProcessingToCompleted() {
        Transfer transfer = createTransfer();
        transfer.markAsProcessing();

        transfer.complete();

        assertEquals(TransferStatus.COMPLETED, transfer.getStatus());
    }

    @Test
    void shouldMoveFromProcessingToFailed() {
        Transfer transfer = createTransfer();
        transfer.markAsProcessing();

        transfer.fail();

        assertEquals(TransferStatus.FAILED, transfer.getStatus());
    }

    @Test
    void shouldNotCompleteTransferThatIsNotProcessing() {
        Transfer transfer = createTransfer();

        assertThrows(IllegalStateException.class, transfer::complete);
    }

    @Test
    void shouldNotProcessCompletedTransfer() {
        Transfer transfer = createTransfer();
        transfer.markAsProcessing();
        transfer.complete();

        assertThrows(IllegalStateException.class, transfer::markAsProcessing);
    }

    @Test
    void shouldNotFailCompletedTransfer() {
        Transfer transfer = createTransfer();
        transfer.markAsProcessing();
        transfer.complete();

        assertThrows(IllegalStateException.class, transfer::fail);
    }

    @Test
    void shouldMoveFromPendingToFailedPermanently() {
        Transfer transfer = createTransfer();

        transfer.failPermanently();

        assertEquals(TransferStatus.FAILED, transfer.getStatus());
    }

    @Test
    void shouldMoveFromProcessingToFailedPermanently() {
        Transfer transfer = createTransfer();
        transfer.markAsProcessing();

        transfer.failPermanently();

        assertEquals(TransferStatus.FAILED, transfer.getStatus());
    }

    @Test
    void shouldNotFailPermanentlyCompletedTransfer() {
        Transfer transfer = createTransfer();
        transfer.markAsProcessing();
        transfer.complete();

        assertThrows(IllegalStateException.class, transfer::failPermanently);
    }

    private Transfer createTransfer() {
        return new Transfer(
                sourceAccount,
                destinationAccount,
                new BigDecimal("100.00"),
                IDEMPOTENCY_KEY
        );
    }
}
