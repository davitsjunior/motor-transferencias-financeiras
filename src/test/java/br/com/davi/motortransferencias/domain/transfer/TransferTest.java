
package br.com.davi.motortransferencias.domain.transfer;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TransferTest {

    private Account sourceAccount;
    private Account destinationAccount;

    @BeforeEach
    void setUp() {
        sourceAccount = new Account("100001", "Davi");
        destinationAccount = new Account("100002", "Junior");
    }

    @Test
    void shouldCreateTransferWithPendingStatus() {
        Transfer transfer = new Transfer(
                sourceAccount,
                destinationAccount,
                new BigDecimal("100.00")
        );

        assertEquals(TransferStatus.PENDING, transfer.getStatus());
        assertEquals(0, new BigDecimal("100.00").compareTo(transfer.getAmount()));
        assertNotNull(transfer.getCreatedAt());
        assertNotNull(transfer.getUpdatedAt());
    }

    @Test
    void shouldRejectNullSourceAccount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(null, destinationAccount, new BigDecimal("100.00"))
        );
    }

    @Test
    void shouldRejectNullDestinationAccount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(sourceAccount, null, new BigDecimal("100.00"))
        );
    }

    @Test
    void shouldRejectSameSourceAndDestinationAccount() {
        Account account = new Account("100003", "João");

        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(account, account, new BigDecimal("100.00"))
        );
    }

    @Test
    void shouldRejectDifferentObjectsRepresentingSameAccount() {
        Account source = new Account("100003", "João");
        Account destination = new Account("100004", "Maria");

        // Simula duas referências à mesma conta persistida.
        // O ID será preenchido pelo JPA em produção.
        // Para este cenário, precisamos de uma forma controlada de atribuí-lo.
    }

    @Test
    void shouldRejectNullAmount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(sourceAccount, destinationAccount, null)
        );
    }

    @Test
    void shouldRejectZeroAmount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(sourceAccount, destinationAccount, BigDecimal.ZERO)
        );
    }

    @Test
    void shouldRejectNegativeAmount() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(sourceAccount, destinationAccount, new BigDecimal("-10.00"))
        );
    }

    @Test
    void shouldRejectAmountWithMoreThanTwoDecimalPlaces() {
        assertThrows(IllegalArgumentException.class, () ->
                new Transfer(sourceAccount, destinationAccount, new BigDecimal("10.999"))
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

    private Transfer createTransfer() {
        return new Transfer(
                sourceAccount,
                destinationAccount,
                new BigDecimal("100.00")
        );
    }
}
