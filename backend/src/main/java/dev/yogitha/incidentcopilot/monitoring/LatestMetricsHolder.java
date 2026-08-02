package dev.yogitha.incidentcopilot.monitoring;

import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * Shared holder for the most recently polled snapshot. Exists as its own bean
 * (rather than living on {@code ScheduledMonitor} directly) to avoid a
 * circular Spring dependency: {@code ScheduledMonitor} depends on
 * {@code List<AnomalyListener>} (which includes the agent), and the agent
 * needs the latest snapshot — if the agent depended on {@code ScheduledMonitor}
 * directly, that would be a cycle. Both depend on this instead.
 */
@Component
public class LatestMetricsHolder {
    private final AtomicReference<MetricsSnapshot> latest =
            new AtomicReference<>(new MetricsSnapshot(System.currentTimeMillis(), 0, 0, 0.0));

    public void set(MetricsSnapshot snapshot) {
        latest.set(snapshot);
    }

    public MetricsSnapshot get() {
        return latest.get();
    }
}
