package br.com.davi.motortransferencias.domain.account.repository;

import br.com.davi.motortransferencias.domain.account.entity.AccountBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountBalanceRepository
        extends JpaRepository<AccountBalance, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
    SELECT balance
    FROM AccountBalance balance
    WHERE balance.accountId = :accountId
    """)
    Optional<AccountBalance> findByAccountIdForUpdate(
            @Param("accountId") Long accountId
    );
}