package br.com.davi.motortransferencias.domain.messaging.repository;

import br.com.davi.motortransferencias.domain.messaging.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProcessedEventRepository
        extends JpaRepository<ProcessedEvent, Long> {

    boolean existsByEventId(UUID eventId);
}