package br.com.davi.motortransferencias.domain.account;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Service
public class AccountBalanceService {

    private final AccountBalanceRepository accountBalanceRepository;

    public AccountBalanceService(
            AccountBalanceRepository accountBalanceRepository) {
        this.accountBalanceRepository = accountBalanceRepository;
    }

    @Transactional
    public void reserve(Long accountId, BigDecimal amount) {

        if (accountId == null) {
            throw new IllegalArgumentException("Account ID is required");
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Reservation amount must be positive");
        }

        AccountBalance balance = accountBalanceRepository
                .findByAccountIdForUpdate(accountId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Account balance not found"));

        if (balance.getAccount().getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Account is not active");
        }

        if (balance.getAvailableBalance().compareTo(amount) < 0) {
            throw new IllegalArgumentException("Insufficient available balance");
        }

        balance.reserve(amount);
    }
}