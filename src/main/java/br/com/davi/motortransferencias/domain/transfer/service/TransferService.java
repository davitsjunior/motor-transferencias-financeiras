
package br.com.davi.motortransferencias.domain.transfer.service;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.account.AccountStatus;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class TransferService {

    private final AccountRepository accountRepository;
    private final AccountBalanceService accountBalanceService;
    private final TransferRepository transferRepository;

    public TransferService(
            AccountRepository accountRepository,
            AccountBalanceService accountBalanceService,
            TransferRepository transferRepository
    ) {
        this.accountRepository = accountRepository;
        this.accountBalanceService = accountBalanceService;
        this.transferRepository = transferRepository;
    }

    @Transactional
    public Transfer initiateTransfer(
            Long sourceAccountId,
            Long destinationAccountId,
            BigDecimal amount
    ) {
        Account sourceAccount = accountRepository.findById(sourceAccountId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Source account not found"));

        Account destinationAccount = accountRepository.findById(destinationAccountId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Destination account not found"));

        validateActiveAccount(sourceAccount);
        validateActiveAccount(destinationAccount);

        Transfer transfer = new Transfer(
                sourceAccount,
                destinationAccount,
                amount
        );

        accountBalanceService.reserve(sourceAccountId, amount);

        return transferRepository.save(transfer);
    }

    private void validateActiveAccount(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Account is not active");
        }
    }
}
