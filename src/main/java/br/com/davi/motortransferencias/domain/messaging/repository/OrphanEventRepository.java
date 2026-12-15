package br.com.davi.motortransferencias.domain.messaging.repository;

import br.com.davi.motortransferencias.domain.messaging.entity.OrphanEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrphanEventRepository extends JpaRepository<OrphanEvent, Long> {

    Optional<OrphanEvent> findByEventId(UUID eventId);

    boolean existsByEventId(UUID eventId);
}