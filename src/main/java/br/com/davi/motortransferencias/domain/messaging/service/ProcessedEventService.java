package br.com.davi.motortransferencias.domain.messaging.service;

import br.com.davi.motortransferencias.domain.messaging.entity.ProcessedEvent;
import br.com.davi.motortransferencias.domain.messaging.repository.ProcessedEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ProcessedEventService {

    private final ProcessedEventRepository processedEventRepository;

    public ProcessedEventService(
            ProcessedEventRepository processedEventRepository
    ) {
        this.processedEventRepository = processedEventRepository;
    }

    @Transactional(readOnly = true)
    public boolean isProcessed(UUID eventId) {
        if (eventId == null) {
            throw new IllegalArgumentException("Event ID is required");
        }

        return processedEventRepository.existsByEventId(eventId);
    }

    @Transactional
    public void register(UUID eventId, String eventType) {
        ProcessedEvent processedEvent = new ProcessedEvent(eventId, eventType);
        processedEventRepository.save(processedEvent);
    }
}