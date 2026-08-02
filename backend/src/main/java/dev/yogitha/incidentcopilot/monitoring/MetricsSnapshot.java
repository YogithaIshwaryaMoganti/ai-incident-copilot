package dev.yogitha.incidentcopilot.monitoring;

/** A point-in-time read of real request metrics for a fixed polling window. */
public record MetricsSnapshot(
        long timestampMs, long requestCountInWindow, long errorCountInWindow, double avgLatencyMsInWindow) {

    public double errorRate() {
        return requestCountInWindow == 0 ? 0.0 : (double) errorCountInWindow / requestCountInWindow;
    }
}
