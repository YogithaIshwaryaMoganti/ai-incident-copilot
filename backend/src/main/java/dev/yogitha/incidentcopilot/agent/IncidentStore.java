package dev.yogitha.incidentcopilot.agent;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class IncidentStore {
    private final Map<String, Incident> incidents = new ConcurrentHashMap<>();

    public void save(Incident incident) {
        incidents.put(incident.id, incident);
    }

    public Optional<Incident> find(String id) {
        return Optional.ofNullable(incidents.get(id));
    }

    public List<Incident> listAll() {
        return incidents.values().stream()
                .sorted(Comparator.comparingLong((Incident i) -> i.createdAtMs).reversed())
                .toList();
    }
}
