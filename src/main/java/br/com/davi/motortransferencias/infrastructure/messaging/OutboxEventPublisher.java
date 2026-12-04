package br.com.davi.motortransferencias.infrastructure.messaging;

import br.com.davi.motortransferencias.infrastructure.messaging.event.TransferRequestedEvent;

public interface OutboxEventPublisher {

    void publish(TransferRequestedEvent event);
}