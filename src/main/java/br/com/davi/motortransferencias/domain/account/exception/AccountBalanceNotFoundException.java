package br.com.davi.motortransferencias.domain.account.exception;

public class AccountBalanceNotFoundException extends RuntimeException {

    public AccountBalanceNotFoundException(Long accountId) {
        super("Account balance not found for account ID: " + accountId);
    }
}