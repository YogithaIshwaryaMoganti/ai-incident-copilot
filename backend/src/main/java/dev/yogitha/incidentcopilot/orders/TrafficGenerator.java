package dev.yogitha.incidentcopilot.orders;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Generates continuous real HTTP traffic against /api/orders (synthetic
 * transaction monitoring — a real SRE practice), so the auto-instrumented
 * {@code http.server.requests} metric has a real, continuous stream of data
 * for the monitor to observe, rather than requiring a human to manually hit
 * the endpoint for metrics to exist at all.
 */
@Component
public class TrafficGenerator {

    private static final Logger log = LoggerFactory.getLogger(TrafficGenerator.class);
    private final RestClient restClient;

    public TrafficGenerator(@Value("${server.port}") int port) {
        this.restClient = RestClient.create("http://localhost:" + port);
    }

    @Scheduled(fixedDelay = 300)
    public void generateTraffic() {
        try {
            restClient.get().uri("/api/orders").retrieve().toBodilessEntity();
        } catch (Exception e) {
            // Expected during injected chaos — a real failed request, logged (and
            // captured by the log ring buffer the agent can read), not swallowed silently.
            log.warn("Synthetic request to /api/orders failed: {}", e.getMessage());
        }
    }
}
