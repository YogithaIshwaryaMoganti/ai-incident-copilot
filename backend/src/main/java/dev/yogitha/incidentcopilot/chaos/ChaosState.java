package dev.yogitha.incidentcopilot.chaos;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/**
 * Holds the currently-injected chaos parameters. Genuinely affects request
 * handling in {@code OrdersController} — this is real degradation, not a flag
 * that only changes a displayed number.
 */
@Component
public class ChaosState {
    private final AtomicInteger extraLatencyMs = new AtomicInteger(0);
    private final AtomicReference<Double> errorRate = new AtomicReference<>(0.0);

    public int getExtraLatencyMs() {
        return extraLatencyMs.get();
    }

    public void setExtraLatencyMs(int ms) {
        extraLatencyMs.set(Math.max(0, ms));
    }

    public double getErrorRate() {
        return errorRate.get();
    }

    public void setErrorRate(double rate) {
        errorRate.set(Math.min(1.0, Math.max(0.0, rate)));
    }

    public void reset() {
        extraLatencyMs.set(0);
        errorRate.set(0.0);
    }
}
