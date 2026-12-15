package br.com.davi.motortransferencias.infrastructure.observability;

import br.com.davi.motortransferencias.domain.transfer.event.TransferFailedEvent;
import br.com.davi.motortransferencias.domain.transfer.event.TransferSettledEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class TransferMetrics {

    private final MeterRegistry meterRegistry;

    public TransferMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransferSettled(TransferSettledEvent event) {
        meterRegistry.counter("transfers.settled").increment();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTransferFailed(TransferFailedEvent event) {
        meterRegistry.counter("transfers.failed").increment();
    }
}