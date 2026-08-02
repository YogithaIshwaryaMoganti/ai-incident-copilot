package dev.yogitha.incidentcopilot.monitoring;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.Collection;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Reads the REAL {@code http.server.requests} timer that Spring Boot's Actuator
 * auto-instruments for every HTTP endpoint (no manual metric recording needed —
 * this is Micrometer's built-in Web MVC instrumentation). Micrometer counters/
 * timers are cumulative since process start, so each read computes the delta
 * against the previous read to get a real per-window rate.
 */
@Component
public class MetricsReader {

    private final MeterRegistry meterRegistry;

    private long lastTotalCount = 0;
    private double lastTotalTimeSeconds = 0;
    private long lastErrorCount = 0;

    public MetricsReader(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public synchronized MetricsSnapshot readWindow() {
        Collection<Timer> timers = meterRegistry.find("http.server.requests").tag("uri", "/api/orders").timers();

        long totalCount = 0;
        double totalTimeSeconds = 0;
        long errorCount = 0;
        for (Timer timer : timers) {
            totalCount += timer.count();
            totalTimeSeconds += timer.totalTime(TimeUnit.SECONDS);
            if ("SERVER_ERROR".equals(timer.getId().getTag("outcome"))) {
                errorCount += timer.count();
            }
        }

        long deltaCount = totalCount - lastTotalCount;
        double deltaTimeSeconds = totalTimeSeconds - lastTotalTimeSeconds;
        long deltaErrors = errorCount - lastErrorCount;
        double avgLatencyMs = deltaCount <= 0 ? 0.0 : (deltaTimeSeconds / deltaCount) * 1000.0;

        lastTotalCount = totalCount;
        lastTotalTimeSeconds = totalTimeSeconds;
        lastErrorCount = errorCount;

        return new MetricsSnapshot(System.currentTimeMillis(), Math.max(deltaCount, 0), Math.max(deltaErrors, 0), avgLatencyMs);
    }
}
