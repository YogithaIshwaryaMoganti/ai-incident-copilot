package dev.yogitha.incidentcopilot.incidents;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Caches real historical incidents from public Statuspage feeds and exposes a
 * simple keyword search — this is the agent's tool for finding similar past
 * incidents. Refetched hourly rather than per tool-call, since this is
 * reference data that doesn't need to be second-fresh.
 */
@Service
public class HistoricalIncidentService {

    private static final Logger log = LoggerFactory.getLogger(HistoricalIncidentService.class);

    private record Source(String name, String baseUrl) {}

    private static final List<Source> SOURCES = List.of(
            new Source("github", "https://www.githubstatus.com"),
            new Source("cloudflare", "https://www.cloudflarestatus.com"));

    private final StatuspageClient client = new StatuspageClient();
    private final List<HistoricalIncident> cache = new CopyOnWriteArrayList<>();

    @PostConstruct
    public void initialFetch() {
        refresh();
    }

    @Scheduled(fixedRate = 3_600_000)
    public void refresh() {
        List<HistoricalIncident> fresh = new ArrayList<>();
        for (Source source : SOURCES) {
            try {
                fresh.addAll(client.fetch(source.name(), source.baseUrl()));
            } catch (Exception e) {
                log.warn("Failed to fetch historical incidents from {}: {}", source.name(), e.getMessage());
            }
        }
        if (!fresh.isEmpty()) {
            cache.clear();
            cache.addAll(fresh);
            log.info("Refreshed historical incident cache: {} incidents across {} sources", fresh.size(), SOURCES.size());
        }
    }

    public List<HistoricalIncident> search(String query, int limit) {
        return filterByKeyword(cache, query, limit);
    }

    /** Pure filtering logic, extracted so it's testable without a live network call. */
    static List<HistoricalIncident> filterByKeyword(List<HistoricalIncident> incidents, String query, int limit) {
        String needle = query.toLowerCase(Locale.ROOT);
        return incidents.stream()
                .filter(i -> i.name().toLowerCase(Locale.ROOT).contains(needle)
                        || (i.summary() != null && i.summary().toLowerCase(Locale.ROOT).contains(needle)))
                .limit(limit)
                .toList();
    }

    public int cacheSize() {
        return cache.size();
    }
}
