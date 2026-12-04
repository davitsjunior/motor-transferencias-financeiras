package br.com.davi.motortransferencias.presentation.account.dto;

import br.com.davi.motortransferencias.domain.account.entity.Account;

import java.time.OffsetDateTime;

public record AccountResponse(
        Long id,
        String accountNumber,
        String holderName,
        String status,
        OffsetDateTime createdAt
) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getHolderName(),
                account.getStatus().name(),
                account.getCreatedAt()
        );
    }
}