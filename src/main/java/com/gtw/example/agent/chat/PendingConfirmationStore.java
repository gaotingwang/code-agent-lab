package com.gtw.example.agent.chat;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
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
