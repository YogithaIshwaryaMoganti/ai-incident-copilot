package dev.yogitha.incidentcopilot.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class AnomalyDetectorTest {

    private MetricsSnapshot snapshot(long count, long errors, double avgLatencyMs) {
        return new MetricsSnapshot(System.currentTimeMillis(), count, errors, avgLatencyMs);
    }

    @Test
    void healthyFlatBaselineNeverFlags() {
        AnomalyDetector detector = new AnomalyDetector(20);
        for (int i = 0; i < 30; i++) {
            List<AnomalyDetector.AnomalyResult> anomalies = detector.check(snapshot(10, 0, 2.0 + Math.random()));
            assertThat(anomalies).isEmpty();
        }
    }

    @Test
    void latencySpikeIsFlaggedAfterBaselineEstablished() {
        AnomalyDetector detector = new AnomalyDetector(20);
        for (int i = 0; i < 10; i++) {
            detector.check(snapshot(10, 0, 2.0));
        }
        List<AnomalyDetector.AnomalyResult> anomalies = detector.check(snapshot(10, 0, 300.0));
        assertThat(anomalies).anyMatch(a -> a.category().equals("latency"));
    }

    @Test
    void errorRateSpikeIsFlaggedAfterBaselineEstablished() {
        AnomalyDetector detector = new AnomalyDetector(20);
        for (int i = 0; i < 10; i++) {
            detector.check(snapshot(10, 0, 2.0));
        }
        List<AnomalyDetector.AnomalyResult> anomalies = detector.check(snapshot(10, 8, 2.0));
        assertThat(anomalies).anyMatch(a -> a.category().equals("error_rate"));
    }

    @Test
    void doesNotFlagBeforeEnoughBaselineHistory() {
        AnomalyDetector detector = new AnomalyDetector(20);
        detector.check(snapshot(10, 0, 2.0));
        List<AnomalyDetector.AnomalyResult> anomalies = detector.check(snapshot(10, 0, 300.0));
        assertThat(anomalies).isEmpty();
    }

    @Test
    void smallAbsoluteLatencyChangeOnFastBaselineIsNotFlagged() {
        AnomalyDetector detector = new AnomalyDetector(20);
        for (int i = 0; i < 10; i++) {
            detector.check(snapshot(10, 0, 1.0));
        }
        // 3ms is "3x baseline" but nowhere near the 50ms absolute floor.
        List<AnomalyDetector.AnomalyResult> anomalies = detector.check(snapshot(10, 0, 3.0));
        assertThat(anomalies).isEmpty();
    }

    @Test
    void emptyWindowIsIgnored() {
        AnomalyDetector detector = new AnomalyDetector(20);
        for (int i = 0; i < 10; i++) {
            detector.check(snapshot(10, 0, 2.0));
        }
        List<AnomalyDetector.AnomalyResult> anomalies = detector.check(snapshot(0, 0, 0.0));
        assertThat(anomalies).isEmpty();
    }
}
