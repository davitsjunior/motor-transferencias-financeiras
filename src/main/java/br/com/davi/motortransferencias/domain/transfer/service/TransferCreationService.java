package br.com.davi.motortransferencias.domain.transfer.service;

import br.com.davi.motortransferencias.domain.account.AccountStatus;
import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.account.repository.AccountRepository;
import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.outbox.service.OutboxEventService;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;

@Service
public class TransferCreationService {

    private final AccountRepository accountRepository;
    private final AccountBalanceService accountBalanceService;
    private final TransferRepository transferRepository;
    private final OutboxEventService outboxEventService;
    private final ObjectMapper objectMapper;

    public TransferCreationService(
            AccountRepository accountRepository,
            AccountBalanceService accountBalanceService,
            TransferRepository transferRepository,
            OutboxEventService outboxEventService,
            ObjectMapper objectMapper
    ) {
        this.accountRepository = accountRepository;
        this.accountBalanceService = accountBalanceService;
        this.transferRepository = transferRepository;
        this.outboxEventService = outboxEventService;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transfer create(
            Long sourceAccountId,
            Long destinationAccountId,
            BigDecimal amount,
            String idempotencyKey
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
                amount,
                idempotencyKey
        );

        accountBalanceService.reserve(sourceAccountId, amount);

        Transfer savedTransfer = transferRepository.save(transfer);

        createTransferRequestedEvent(savedTransfer);

        return savedTransfer;
    }

    private void createTransferRequestedEvent(Transfer transfer) {
        TransferRequestedPayload payload = new TransferRequestedPayload(
                transfer.getSourceAccount().getId(),
                transfer.getDestinationAccount().getId(),
                transfer.getAmount()
        );

        try {
            String jsonPayload = objectMapper.writeValueAsString(payload);

            outboxEventService.createEvent(
                    "TRANSFER",
                    transfer.getId().toString(),
                    "TRANSFER_REQUESTED",
                    jsonPayload
            );

        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Não foi possível serializar o evento da transferência",
                    exception
            );
        }
    }

    private void validateActiveAccount(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Account is not active");
        }
    }

    private record TransferRequestedPayload(
            Long sourceAccountId,
            Long destinationAccountId,
            BigDecimal amount
    ) {}
}
