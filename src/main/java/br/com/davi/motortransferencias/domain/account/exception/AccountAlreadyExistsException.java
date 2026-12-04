package br.com.davi.motortransferencias.domain.account.exception;

public class AccountAlreadyExistsException extends RuntimeException {

    public AccountAlreadyExistsException(String accountNumber) {
        super("Account number already exists: " + accountNumber);
    }
}
