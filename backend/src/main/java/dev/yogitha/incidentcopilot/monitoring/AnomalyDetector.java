package dev.yogitha.incidentcopilot.monitoring;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Rolling-baseline anomaly detection over real metric windows. A reading only
 * counts as an anomaly if it clearly exceeds BOTH a relative threshold (vs.
 * this service's own recent baseline — mean + 3 std-dev, or 2x the mean,
 * whichever is larger, so a near-zero-variance baseline doesn't make a tiny
 * absolute change look anomalous) AND a hard absolute floor (so noise in an
 * already-fast/clean baseline never triggers on its own).
 */
public class AnomalyDetector {

    public record AnomalyResult(String category, String reason, double observedValue, double baselineMean) {}

    private static final double LATENCY_ABSOLUTE_FLOOR_MS = 50.0;
    private static final double ERROR_RATE_ABSOLUTE_FLOOR = 0.15;
    private static final int MIN_HISTORY_FOR_BASELINE = 3;

    private final Deque<MetricsSnapshot> history = new ArrayDeque<>();
    private final int maxHistory;

    public AnomalyDetector(int maxHistory) {
        this.maxHistory = maxHistory;
    }

    public List<AnomalyResult> check(MetricsSnapshot latest) {
        List<AnomalyResult> anomalies = new ArrayList<>();

        if (latest.requestCountInWindow() > 0) {
            checkLatency(latest).ifPresent(anomalies::add);
            checkErrorRate(latest).ifPresent(anomalies::add);
        }

        history.addLast(latest);
        while (history.size() > maxHistory) {
            history.removeFirst();
        }
        return anomalies;
    }

    private java.util.Optional<AnomalyResult> checkLatency(MetricsSnapshot latest) {
        double[] baseline = history.stream()
                .filter(s -> s.requestCountInWindow() > 0)
                .mapToDouble(MetricsSnapshot::avgLatencyMsInWindow)
                .toArray();
        if (baseline.length < MIN_HISTORY_FOR_BASELINE) {
            return java.util.Optional.empty();
        }
        double mean = mean(baseline);
        double threshold = Math.max(mean + 3 * stddev(baseline, mean), mean * 2.0);
        if (latest.avgLatencyMsInWindow() > threshold && latest.avgLatencyMsInWindow() > LATENCY_ABSOLUTE_FLOOR_MS) {
            return java.util.Optional.of(new AnomalyResult(
                    "latency",
                    String.format(
                            "Avg latency %.1fms exceeds baseline %.1fms (threshold %.1fms)",
                            latest.avgLatencyMsInWindow(), mean, threshold),
                    latest.avgLatencyMsInWindow(),
                    mean));
        }
        return java.util.Optional.empty();
    }

    private java.util.Optional<AnomalyResult> checkErrorRate(MetricsSnapshot latest) {
        double[] baseline = history.stream()
                .filter(s -> s.requestCountInWindow() > 0)
                .mapToDouble(MetricsSnapshot::errorRate)
                .toArray();
        if (baseline.length < MIN_HISTORY_FOR_BASELINE) {
            return java.util.Optional.empty();
        }
        double mean = mean(baseline);
        double threshold = Math.max(mean + 3 * stddev(baseline, mean), mean * 2.0);
        if (latest.errorRate() > threshold && latest.errorRate() > ERROR_RATE_ABSOLUTE_FLOOR) {
            return java.util.Optional.of(new AnomalyResult(
                    "error_rate",
                    String.format(
                            "Error rate %.1f%% exceeds baseline %.1f%% (threshold %.1f%%)",
                            latest.errorRate() * 100, mean * 100, threshold * 100),
                    latest.errorRate(),
                    mean));
        }
        return java.util.Optional.empty();
    }

    private static double mean(double[] values) {
        double sum = 0;
        for (double v : values) sum += v;
        return sum / values.length;
    }

    private static double stddev(double[] values, double mean) {
        double sumSq = 0;
        for (double v : values) sumSq += (v - mean) * (v - mean);
        return Math.sqrt(sumSq / values.length);
    }
}
