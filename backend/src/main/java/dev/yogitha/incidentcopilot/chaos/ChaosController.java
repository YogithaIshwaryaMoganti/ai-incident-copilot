package dev.yogitha.incidentcopilot.chaos;

import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Deliberately injects real, observable degradation — see docs/architecture.md. */
@RestController
@RequestMapping("/api/chaos")
public class ChaosController {

    private final ChaosState chaosState;

    public ChaosController(ChaosState chaosState) {
        this.chaosState = chaosState;
    }

    public record LatencyRequest(int ms) {}

    public record ErrorRateRequest(double rate) {}

    @PostMapping("/latency")
    public Map<String, Object> injectLatency(@RequestBody LatencyRequest request) {
        chaosState.setExtraLatencyMs(request.ms());
        return status();
    }

    @PostMapping("/error-rate")
    public Map<String, Object> injectErrorRate(@RequestBody ErrorRateRequest request) {
        chaosState.setErrorRate(request.rate());
        return status();
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        chaosState.reset();
        return status();
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
                "extraLatencyMs", chaosState.getExtraLatencyMs(),
                "errorRate", chaosState.getErrorRate());
    }
}
