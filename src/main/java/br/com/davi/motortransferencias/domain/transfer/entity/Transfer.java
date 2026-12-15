
package br.com.davi.motortransferencias.domain.transfer.entity;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.transfer.TransferStatus;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "transfers")
public class Transfer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "idempotency_key", length = 100)
    private String idempotencyKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_account_id", nullable = false)
    private Account sourceAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_account_id", nullable = false)
    private Account destinationAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransferStatus status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected Transfer() {
        // Construtor exigido pelo JPA
    }

    public Transfer(
            Account sourceAccount,
            Account destinationAccount,
            BigDecimal amount,
            String idempotencyKey
    ) {
        validate(sourceAccount, destinationAccount, amount);
        validateIdempotencyKey(idempotencyKey);

        this.sourceAccount = sourceAccount;
        this.destinationAccount = destinationAccount;
        this.amount = amount;
        this.idempotencyKey = idempotencyKey;
        this.status = TransferStatus.PENDING;
        this.createdAt = OffsetDateTime.now();
        this.updatedAt = this.createdAt;
    }

    private void validate(
            Account sourceAccount,
            Account destinationAccount,
            BigDecimal amount
    ) {
        if (sourceAccount == null || destinationAccount == null) {
            throw new IllegalArgumentException(
                    "Source and destination accounts are required"
            );
        }

        if (sourceAccount == destinationAccount
                || (sourceAccount.getId() != null
                && sourceAccount.getId().equals(destinationAccount.getId()))) {

            throw new IllegalArgumentException(
                    "Source and destination accounts must be different"
            );
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Transfer amount must be positive"
            );
        }

        if (amount.scale() > 2) {
            throw new IllegalArgumentException(
                    "Transfer amount must have at most two decimal places"
            );
        }
    }

    private void validateIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException(
                    "Idempotency key is required"
            );
        }

        if (idempotencyKey.length() > 100) {
            throw new IllegalArgumentException(
                    "Idempotency key must have at most 100 characters"
            );
        }
    }

    public void markAsProcessing() {
        if (this.status != TransferStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending transfers can be processed"
            );
        }

        this.status = TransferStatus.PROCESSING;
        this.updatedAt = OffsetDateTime.now();
    }

    public void complete() {
        if (this.status != TransferStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only processing transfers can be completed"
            );
        }

        this.status = TransferStatus.COMPLETED;
        this.updatedAt = OffsetDateTime.now();
    }

    public void fail() {
        if (this.status != TransferStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only processing transfers can fail"
            );
        }

        this.status = TransferStatus.FAILED;
        this.updatedAt = OffsetDateTime.now();
    }

    public void failPermanently() {
        if (this.status != TransferStatus.PENDING
                && this.status != TransferStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Only pending or processing transfers can fail permanently"
            );
        }

        this.status = TransferStatus.FAILED;
        this.updatedAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Account getSourceAccount() {
        return sourceAccount;
    }

    public Account getDestinationAccount() {
        return destinationAccount;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
