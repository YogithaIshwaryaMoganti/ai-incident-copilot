package dev.yogitha.incidentcopilot.controller;

import dev.yogitha.incidentcopilot.chaos.ChaosState;
import dev.yogitha.incidentcopilot.incidents.HistoricalIncidentService;
import dev.yogitha.incidentcopilot.monitoring.MetricsSnapshot;
import dev.yogitha.incidentcopilot.monitoring.LatestMetricsHolder;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/status")
public class StatusController {

    private final LatestMetricsHolder latestMetricsHolder;
    private final ChaosState chaosState;
    private final HistoricalIncidentService historicalIncidentService;

    public StatusController(LatestMetricsHolder latestMetricsHolder, ChaosState chaosState, HistoricalIncidentService historicalIncidentService) {
        this.latestMetricsHolder = latestMetricsHolder;
        this.chaosState = chaosState;
        this.historicalIncidentService = historicalIncidentService;
    }

    @GetMapping
    public Map<String, Object> status() {
        MetricsSnapshot snapshot = latestMetricsHolder.get();
        return Map.of(
                "requestCountInWindow", snapshot.requestCountInWindow(),
                "errorCountInWindow", snapshot.errorCountInWindow(),
                "avgLatencyMsInWindow", snapshot.avgLatencyMsInWindow(),
                "errorRate", snapshot.errorRate(),
                "chaosExtraLatencyMs", chaosState.getExtraLatencyMs(),
                "chaosErrorRate", chaosState.getErrorRate(),
                "historicalIncidentCacheSize", historicalIncidentService.cacheSize());
    }
}
