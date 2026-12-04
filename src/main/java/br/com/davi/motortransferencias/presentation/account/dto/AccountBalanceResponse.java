package br.com.davi.motortransferencias.presentation.account.dto;

import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AccountBalanceResponse(
        Long accountId,
        BigDecimal availableBalance,
        BigDecimal reservedBalance,
        OffsetDateTime updatedAt
) {

    public static AccountBalanceResponse from(AccountBalance balance) {
        return new AccountBalanceResponse(
                balance.getAccountId(),
                balance.getAvailableBalance(),
                balance.getReservedBalance(),
                balance.getUpdatedAt()
        );
    }
}