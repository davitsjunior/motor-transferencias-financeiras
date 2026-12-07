package br.com.davi.motortransferencias.domain.ledger.service;

import br.com.davi.motortransferencias.domain.ledger.entity.LedgerEntry;
import br.com.davi.motortransferencias.domain.ledger.entity.LedgerEntryType;
import br.com.davi.motortransferencias.domain.ledger.repository.LedgerEntryRepository;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;

    public LedgerService(LedgerEntryRepository ledgerEntryRepository) {
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @Transactional
    public void recordTransfer(Transfer transfer) {

        if (transfer == null) {
            throw new IllegalArgumentException("Transfer is required");
        }

        LedgerEntry debit = new LedgerEntry(
                transfer.getSourceAccount(),
                transfer,
                LedgerEntryType.DEBIT,
                transfer.getAmount()
        );

        LedgerEntry credit = new LedgerEntry(
                transfer.getDestinationAccount(),
                transfer,
                LedgerEntryType.CREDIT,
                transfer.getAmount()
        );

        ledgerEntryRepository.save(debit);
        ledgerEntryRepository.save(credit);
    }
}