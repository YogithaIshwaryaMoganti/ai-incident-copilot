package dev.yogitha.incidentcopilot.monitoring;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls real metrics every 2s and fans out any detected anomaly to all
 * registered listeners. {@code MetricsReader.readWindow()} is stateful (it
 * computes a delta against its own last read), so it must only ever be
 * called from this one scheduled poller — other callers (the status
 * endpoint, the agent's get_current_metrics tool) read {@link LatestMetricsHolder}
 * instead of calling readWindow() themselves, or they'd silently corrupt
 * each other's delta windows by consuming part of the cumulative counters.
 * (The result is also published via a separate holder bean rather than a
 * getter here, to avoid a circular Spring dependency — see its javadoc.)
 */
@Component
public class ScheduledMonitor {

    private static final Logger log = LoggerFactory.getLogger(ScheduledMonitor.class);
    private static final int BASELINE_WINDOW_SIZE = 20;

    private final MetricsReader metricsReader;
    private final AnomalyDetector anomalyDetector;
    private final List<AnomalyListener> listeners;
    private final LatestMetricsHolder latestMetricsHolder;

    public ScheduledMonitor(MetricsReader metricsReader, List<AnomalyListener> listeners, LatestMetricsHolder latestMetricsHolder) {
        this.metricsReader = metricsReader;
        this.anomalyDetector = new AnomalyDetector(BASELINE_WINDOW_SIZE);
        this.listeners = listeners;
        this.latestMetricsHolder = latestMetricsHolder;
    }

    @Scheduled(fixedDelay = 2000)
    public void poll() {
        MetricsSnapshot snapshot = metricsReader.readWindow();
        latestMetricsHolder.set(snapshot);
        List<AnomalyDetector.AnomalyResult> anomalies = anomalyDetector.check(snapshot);
        if (!anomalies.isEmpty()) {
            log.warn("Anomaly detected: {}", anomalies);
            for (AnomalyListener listener : listeners) {
                listener.onAnomaly(anomalies, snapshot);
            }
        }
    }
}
