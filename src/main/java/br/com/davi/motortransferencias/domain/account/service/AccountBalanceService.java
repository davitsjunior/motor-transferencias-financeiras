package br.com.davi.motortransferencias.domain.account.service;

import br.com.davi.motortransferencias.domain.account.AccountStatus;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.exception.AccountBalanceNotFoundException;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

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

    @Transactional
    public void consumeReservation(Long accountId, BigDecimal amount) {

        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException("Account ID must be positive");
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Consumption amount must be positive"
            );
        }

        AccountBalance balance = accountBalanceRepository
                .findByAccountIdForUpdate(accountId)
                .orElseThrow(() ->
                        new AccountBalanceNotFoundException(accountId));

        balance.consumeReservation(amount);
    }

    @Transactional
    public void deposit(Long accountId, BigDecimal amount) {

        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException("Account ID must be positive");
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Deposit amount must be positive");
        }

        AccountBalance balance = accountBalanceRepository
                .findByAccountIdForUpdate(accountId)
                .orElseThrow(() ->
                        new AccountBalanceNotFoundException(accountId));

        if (balance.getAccount().getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Account is not active");
        }

        balance.deposit(amount);
    }

    @Transactional(readOnly = true)
    public AccountBalance getBalance(Long accountId) {

        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException("Account ID must be positive");
        }

        return accountBalanceRepository.findById(accountId)
                .orElseThrow(() ->
                        new AccountBalanceNotFoundException(accountId));
    }

    @Transactional
    public void releaseReservation(Long accountId, BigDecimal amount) {

        if (accountId == null || accountId <= 0) {
            throw new IllegalArgumentException("Account ID must be positive");
        }

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Release amount must be positive"
            );
        }

        AccountBalance balance = accountBalanceRepository
                .findByAccountIdForUpdate(accountId)
                .orElseThrow(() ->
                        new AccountBalanceNotFoundException(accountId));

        balance.releaseReservation(amount);
    }
}