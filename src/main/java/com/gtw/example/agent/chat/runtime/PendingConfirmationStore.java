package com.gtw.example.agent.chat.runtime;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.gtw.example.agent.chat.model.PendingConfirmation;
import org.springframework.stereotype.Component;

@Component
public class PendingConfirmationStore {

    private final Map<String, PendingConfirmation> storage = new ConcurrentHashMap<String, PendingConfirmation>();

    public void save(PendingConfirmation pendingConfirmation) {
        storage.put(pendingConfirmation.confirmationId(), pendingConfirmation);
    }

    public Optional<PendingConfirmation> remove(String confirmationId) {
        return Optional.ofNullable(storage.remove(confirmationId));
    }
}
