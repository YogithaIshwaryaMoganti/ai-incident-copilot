package dev.yogitha.incidentcopilot.incidents;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class HistoricalIncidentServiceTest {

    private final HistoricalIncident latencyIncident =
            new HistoricalIncident("github", "1", "Elevated API latency", "resolved", "minor", "2026-01-01", "Some requests were slow.");
    private final HistoricalIncident outageIncident =
            new HistoricalIncident("cloudflare", "2", "Network outage in EU", "resolved", "major", "2026-02-01", "Full network outage.");

    @Test
    void filtersByNameMatch() {
        List<HistoricalIncident> results =
                HistoricalIncidentService.filterByKeyword(List.of(latencyIncident, outageIncident), "latency", 10);
        assertThat(results).containsExactly(latencyIncident);
    }

    @Test
    void filtersBySummaryMatch() {
        List<HistoricalIncident> results =
                HistoricalIncidentService.filterByKeyword(List.of(latencyIncident, outageIncident), "slow", 10);
        assertThat(results).containsExactly(latencyIncident);
    }

    @Test
    void isCaseInsensitive() {
        List<HistoricalIncident> results =
                HistoricalIncidentService.filterByKeyword(List.of(latencyIncident, outageIncident), "OUTAGE", 10);
        assertThat(results).containsExactly(outageIncident);
    }

    @Test
    void respectsLimit() {
        List<HistoricalIncident> results =
                HistoricalIncidentService.filterByKeyword(List.of(latencyIncident, outageIncident), "e", 1);
        assertThat(results).hasSize(1);
    }

    @Test
    void returnsEmptyWhenNoMatch() {
        List<HistoricalIncident> results =
                HistoricalIncidentService.filterByKeyword(List.of(latencyIncident, outageIncident), "database deadlock", 10);
        assertThat(results).isEmpty();
    }
}
