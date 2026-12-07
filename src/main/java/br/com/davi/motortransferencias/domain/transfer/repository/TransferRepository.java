
package br.com.davi.motortransferencias.domain.transfer.repository;

import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT transfer
    FROM Transfer transfer
    WHERE transfer.id = :transferId
    """)
    Optional<Transfer> findByIdForUpdate(
            @Param("transferId") Long transferId
    );
}
