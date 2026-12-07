package br.com.davi.motortransferencias.domain.ledger.repository;

import br.com.davi.motortransferencias.domain.ledger.entity.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerEntryRepository
        extends JpaRepository<LedgerEntry, Long> {
}