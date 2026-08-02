package dev.yogitha.incidentcopilot.monitoring;

import java.util.List;

/** Implemented by anything that should react to a detected anomaly — the real
 * incident-triggering agent (see the agent package) registers as one. */
public interface AnomalyListener {
    void onAnomaly(List<AnomalyDetector.AnomalyResult> anomalies, MetricsSnapshot snapshot);
}
