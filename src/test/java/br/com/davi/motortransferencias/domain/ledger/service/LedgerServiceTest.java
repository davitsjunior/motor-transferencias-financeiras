package br.com.davi.motortransferencias.domain.ledger.service;

import br.com.davi.motortransferencias.domain.account.entity.Account;
import br.com.davi.motortransferencias.domain.ledger.entity.LedgerEntry;
import br.com.davi.motortransferencias.domain.ledger.entity.LedgerEntryType;
import br.com.davi.motortransferencias.domain.ledger.repository.LedgerEntryRepository;
import br.com.davi.motortransferencias.domain.transfer.entity.Transfer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LedgerServiceTest {

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @InjectMocks
    private LedgerService ledgerService;

    @Test
    void shouldCreateBalancedEntriesForTransfer() {

        Account source = new Account("1001", "Conta Origem");
        Account destination = new Account("1002", "Conta Destino");

        ReflectionTestUtils.setField(source, "id", 1L);
        ReflectionTestUtils.setField(destination, "id", 2L);

        Transfer transfer = new Transfer(
                source,
                destination,
                new BigDecimal("100.00"),
                "idempotency-ledger-123"
        );

        ReflectionTestUtils.setField(transfer, "id", 10L);

        ArgumentCaptor<LedgerEntry> captor =
                ArgumentCaptor.forClass(LedgerEntry.class);

        ledgerService.recordTransfer(transfer);

        verify(ledgerEntryRepository, times(2)).save(captor.capture());

        var entries = captor.getAllValues();

        assertEquals(2, entries.size());

// Primeiro lançamento: débito na conta de origem.
        assertEquals(1L, entries.getFirst().getAccount().getId());
        assertEquals(LedgerEntryType.DEBIT, entries.get(0).getType());
        assertEquals(
                0,
                entries.get(0).getAmount().compareTo(new BigDecimal("100.00"))
        );

// Segundo lançamento: crédito na conta de destino.
        assertEquals(2L, entries.get(1).getAccount().getId());
        assertEquals(LedgerEntryType.CREDIT, entries.get(1).getType());
        assertEquals(
                0,
                entries.get(1).getAmount().compareTo(new BigDecimal("100.00"))
        );

// Partidas dobradas: total de débitos = total de créditos.
        BigDecimal totalDebits = entries.stream()
                .filter(entry -> entry.getType() == LedgerEntryType.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalCredits = entries.stream()
                .filter(entry -> entry.getType() == LedgerEntryType.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, totalDebits.compareTo(totalCredits));
    }
}