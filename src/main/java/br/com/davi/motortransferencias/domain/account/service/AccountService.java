package br.com.davi.motortransferencias.domain.account.service;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.exception.AccountAlreadyExistsException;
import br.com.davi.motortransferencias.domain.account.exception.AccountNotFoundException;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final AccountBalanceRepository accountBalanceRepository;

    public AccountService(
            AccountRepository accountRepository,
            AccountBalanceRepository accountBalanceRepository
    ) {
        this.accountRepository = accountRepository;
        this.accountBalanceRepository = accountBalanceRepository;
    }

    @Transactional
    public Account createAccount(String accountNumber, String holderName) {

        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException("Account number is required");
        }

        if (holderName == null || holderName.isBlank()) {
            throw new IllegalArgumentException("Holder name is required");
        }

        if (accountRepository.existsByAccountNumber(accountNumber)) {
            throw new AccountAlreadyExistsException(accountNumber);
        }

        Account account = new Account(accountNumber, holderName);

        Account savedAccount = accountRepository.save(account);

        AccountBalance balance = new AccountBalance(savedAccount);

        accountBalanceRepository.save(balance);

        return savedAccount;
    }

    @Transactional(readOnly = true)
    public Account getAccount(Long accountId) {

        if (accountId == null) {
            throw new IllegalArgumentException("Account ID is required");
        }

        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }
}
