
package br.com.davi.motortransferencias.domain.transfer.service;

import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import br.com.davi.motortransferencias.domain.account.repository.AccountBalanceRepository;
import br.com.davi.motortransferencias.domain.ledger.service.LedgerService;
import br.com.davi.motortransferencias.domain.messaging.service.ProcessedEventService;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.event.TransferSettledEvent;
import br.com.davi.motortransferencias.domain.transfer.exception.TransferNotFoundException;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Service
public class TransferSettlementService {

    private final TransferRepository transferRepository;
    private final AccountBalanceRepository accountBalanceRepository;
    private final LedgerService ledgerService;
    private final ProcessedEventService processedEventService;
    private final ApplicationEventPublisher eventPublisher;

    public TransferSettlementService(
            TransferRepository transferRepository,
            AccountBalanceRepository accountBalanceRepository,
            LedgerService ledgerService,
            ProcessedEventService processedEventService, ApplicationEventPublisher eventPublisher
    ) {
        this.transferRepository = transferRepository;
        this.accountBalanceRepository = accountBalanceRepository;
        this.ledgerService = ledgerService;
        this.processedEventService = processedEventService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void settle(Long transferId, UUID eventId, String eventType) {

        if (transferId == null || transferId <= 0) {
            throw new IllegalArgumentException(
                    "Transfer ID must be positive"
            );
        }

        if (eventId == null) {
            throw new IllegalArgumentException(
                    "Event ID is required"
            );
        }

        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException(
                    "Event type is required"
            );
        }

        // Evita processar novamente um evento já confirmado.
        if (processedEventService.isProcessed(eventId)) {
            return;
        }

        Transfer transfer = transferRepository
                .findByIdForUpdate(transferId)
                .orElseThrow(() -> new TransferNotFoundException(transferId)
                );

        if (processedEventService.isProcessed(eventId)) {
            return;
        }

        transfer.markAsProcessing();

        Long sourceAccountId = transfer.getSourceAccount().getId();
        Long destinationAccountId =
                transfer.getDestinationAccount().getId();

        List<Long> accountIds = Stream.of(
                        sourceAccountId,
                        destinationAccountId
                )
                .sorted()
                .toList();

        AccountBalance sourceBalance = null;
        AccountBalance destinationBalance = null;

        // Bloqueia os saldos sequencialmente em ordem crescente.
        for (Long accountId : accountIds) {

            AccountBalance balance = accountBalanceRepository
                    .findByAccountIdForUpdate(accountId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Account balance not found: " + accountId
                    ));

            if (accountId.equals(sourceAccountId)) {
                sourceBalance = balance;
            }

            if (accountId.equals(destinationAccountId)) {
                destinationBalance = balance;
            }
        }

        sourceBalance.consumeReservation(transfer.getAmount());

        destinationBalance.deposit(transfer.getAmount());

        ledgerService.recordTransfer(transfer);

        transfer.complete();

        // Registro na mesma transação da liquidação.
        processedEventService.register(eventId, eventType);

        eventPublisher.publishEvent(
                new TransferSettledEvent(transfer.getId())
        );
    }
}
