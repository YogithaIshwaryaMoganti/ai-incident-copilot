package dev.yogitha.incidentcopilot.controller;

import dev.yogitha.incidentcopilot.agent.ActionExecutor;
import dev.yogitha.incidentcopilot.agent.Incident;
import dev.yogitha.incidentcopilot.agent.IncidentStore;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    private final IncidentStore incidentStore;
    private final ActionExecutor actionExecutor;

    public IncidentController(IncidentStore incidentStore, ActionExecutor actionExecutor) {
        this.incidentStore = incidentStore;
        this.actionExecutor = actionExecutor;
    }

    @GetMapping
    public List<Incident> list() {
        return incidentStore.listAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Incident> get(@PathVariable String id) {
        return incidentStore.find(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    /** The approval gate: the recommended action only ever executes here, on an explicit human click. */
    @PostMapping("/{id}/approve")
    public ResponseEntity<Map<String, Object>> approve(@PathVariable String id) {
        var incidentOpt = incidentStore.find(id);
        if (incidentOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Incident incident = incidentOpt.get();
        if (incident.getStatus() != Incident.Status.PENDING_APPROVAL) {
            return ResponseEntity.badRequest().body(Map.of("error", "Incident is not pending approval"));
        }
        String result = actionExecutor.execute(incident.recommendedAction);
        incident.markExecuted(result);
        return ResponseEntity.ok(Map.of("id", id, "result", result));
    }

    @PostMapping("/{id}/dismiss")
    public ResponseEntity<Map<String, Object>> dismiss(@PathVariable String id) {
        var incidentOpt = incidentStore.find(id);
        if (incidentOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        incidentOpt.get().markDismissed();
        return ResponseEntity.ok(Map.of("id", id, "status", "dismissed"));
    }
}
