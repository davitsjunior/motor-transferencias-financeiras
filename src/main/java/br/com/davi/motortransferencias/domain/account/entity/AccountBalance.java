package br.com.davi.motortransferencias.domain.account.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "account_balances")
public class AccountBalance {

    @Id
    private Long accountId;

    @OneToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "account_id")
    private Account account;

    @Column(name = "available_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableBalance;

    @Column(name = "reserved_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal reservedBalance;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected AccountBalance() {
    }

    public AccountBalance(Account account) {
        this.account = account;
        this.availableBalance = BigDecimal.ZERO;
        this.reservedBalance = BigDecimal.ZERO;
        this.updatedAt = OffsetDateTime.now();
    }

    public Long getAccountId() {
        return accountId;
    }

    public Account getAccount() {
        return account;
    }

    public BigDecimal getAvailableBalance() {
        return availableBalance;
    }

    public BigDecimal getReservedBalance() {
        return reservedBalance;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void reserve(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Reservation amount must be positive");
        }

        if (availableBalance.compareTo(amount) < 0) {
            throw new IllegalArgumentException("Insufficient available balance");
        }

        this.availableBalance = this.availableBalance.subtract(amount);
        this.reservedBalance = this.reservedBalance.add(amount);
        this.updatedAt = OffsetDateTime.now();
    }

    public void deposit(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Deposit amount must be positive");
        }

        this.availableBalance = this.availableBalance.add(amount);
        this.updatedAt = OffsetDateTime.now();
    }

    public void consumeReservation(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Consumption amount must be positive"
            );
        }

        if (reservedBalance.compareTo(amount) < 0) {
            throw new IllegalArgumentException(
                    "Insufficient reserved balance"
            );
        }

        this.reservedBalance = this.reservedBalance.subtract(amount);
        this.updatedAt = OffsetDateTime.now();
    }

    public void releaseReservation(BigDecimal amount) {

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Release amount must be positive"
            );
        }

        if (reservedBalance.compareTo(amount) < 0) {
            throw new IllegalArgumentException(
                    "Insufficient reserved balance"
            );
        }

        this.reservedBalance = this.reservedBalance.subtract(amount);
        this.availableBalance = this.availableBalance.add(amount);
        this.updatedAt = OffsetDateTime.now();
    }
}