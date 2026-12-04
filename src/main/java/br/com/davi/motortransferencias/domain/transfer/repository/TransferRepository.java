package br.com.davi.motortransferencias.domain.transfer.repository;

import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
}