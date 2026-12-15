package br.com.davi.motortransferencias.domain.transfer.service;

import br.com.davi.motortransferencias.domain.account.service.AccountBalanceService;
import br.com.davi.motortransferencias.domain.messaging.service.ProcessedEventService;
import br.com.davi.motortransferencias.domain.transfer.TransferStatus;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.event.TransferFailedEvent;
import br.com.davi.motortransferencias.domain.transfer.exception.TransferNotFoundException;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TransferFailureService {

    private static final String FAILURE_EVENT_TYPE = "TRANSFER_FAILED";

    private final TransferRepository transferRepository;
    private final AccountBalanceService accountBalanceService;
    private final ProcessedEventService processedEventService;
    private final ApplicationEventPublisher eventPublisher;

    public TransferFailureService(
            TransferRepository transferRepository,
            AccountBalanceService accountBalanceService,
            ProcessedEventService processedEventService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.transferRepository = transferRepository;
        this.accountBalanceService = accountBalanceService;
        this.processedEventService = processedEventService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void failPermanently(Long transferId, UUID eventId) {

        if (transferId == null || transferId <= 0) {
            throw new IllegalArgumentException("Transfer ID must be positive");
        }

        if (eventId == null) {
            throw new IllegalArgumentException("Event ID is required");
        }

        Transfer transfer = transferRepository
                .findByIdForUpdate(transferId)
                .orElseThrow(() -> new TransferNotFoundException(transferId));

        // Se a transferência já terminou, não há reserva a liberar.
        if (transfer.getStatus() == TransferStatus.COMPLETED
                || transfer.getStatus() == TransferStatus.FAILED) {
            return;
        }

        // Evita repetir a operação para um evento já processado.
        if (processedEventService.isProcessed(eventId)) {
            return;
        }

        accountBalanceService.releaseReservation(
                transfer.getSourceAccount().getId(),
                transfer.getAmount()
        );

        transfer.failPermanently();

        processedEventService.register(eventId, FAILURE_EVENT_TYPE);

        eventPublisher.publishEvent(
                new TransferFailedEvent(transfer.getId())
        );
    }
}