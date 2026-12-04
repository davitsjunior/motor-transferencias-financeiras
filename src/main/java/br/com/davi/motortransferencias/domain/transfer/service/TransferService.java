
package br.com.davi.motortransferencias.domain.transfer.service;

import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import br.com.davi.motortransferencias.domain.transfer.exception.IdempotencyConflictException;
import br.com.davi.motortransferencias.domain.transfer.repository.TransferRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class TransferService {

    private final TransferRepository transferRepository;
    private final TransferCreationService transferCreationService;

    public TransferService(
            TransferRepository transferRepository,
            TransferCreationService transferCreationService
    ) {
        this.transferRepository = transferRepository;
        this.transferCreationService = transferCreationService;
    }

    @Transactional
    public Transfer initiateTransfer(
            Long sourceAccountId,
            Long destinationAccountId,
            BigDecimal amount,
            String idempotencyKey
    ) {
        validateIdempotencyKey(idempotencyKey);

        Transfer existingTransfer = findExistingTransfer(idempotencyKey);

        if (existingTransfer != null) {
            validateSameRequest(
                    existingTransfer,
                    sourceAccountId,
                    destinationAccountId,
                    amount
            );

            return existingTransfer;
        }

        try {
            return transferCreationService.create(
                    sourceAccountId,
                    destinationAccountId,
                    amount,
                    idempotencyKey
            );

        } catch (DataIntegrityViolationException exception) {

            // A transação de criação já foi revertida.
            // Agora consultamos a transferência vencedora.
            Transfer concurrentTransfer = findExistingTransfer(idempotencyKey);

            if (concurrentTransfer == null) {
                throw exception;
            }

            validateSameRequest(
                    concurrentTransfer,
                    sourceAccountId,
                    destinationAccountId,
                    amount
            );

            return concurrentTransfer;
        }
    }

    private Transfer findExistingTransfer(String idempotencyKey) {
        return transferRepository.findByIdempotencyKey(idempotencyKey)
                .orElse(null);
    }

    private void validateSameRequest(
            Transfer existingTransfer,
            Long sourceAccountId,
            Long destinationAccountId,
            BigDecimal amount
    ) {
        boolean sameSourceAccount =
                existingTransfer.getSourceAccount().getId().equals(sourceAccountId);

        boolean sameDestinationAccount =
                existingTransfer.getDestinationAccount().getId().equals(destinationAccountId);

        boolean sameAmount =
                amount != null
                        && existingTransfer.getAmount().compareTo(amount) == 0;

        if (!sameSourceAccount || !sameDestinationAccount || !sameAmount) {
            throw new IdempotencyConflictException(
                    "Idempotency key already exists with different transfer data"
            );
        }
    }

    private void validateIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency key is required");
        }

        if (idempotencyKey.length() > 100) {
            throw new IllegalArgumentException(
                    "Idempotency key must have at most 100 characters"
            );
        }
    }
}
