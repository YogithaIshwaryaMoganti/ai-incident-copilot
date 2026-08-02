package dev.yogitha.incidentcopilot.agent;

import dev.yogitha.incidentcopilot.chaos.ChaosState;
import org.springframework.stereotype.Component;

/**
 * Executes exactly one of a small, fixed, safe set of real actions — and
 * only when called from the explicit human-approval endpoint
 * ({@code IncidentController.approve}), never automatically. This is the
 * approval-gate boundary for this project (the equivalent of project 3's
 * "never submit" structural guarantee, expressed here as "never reachable
 * except through the approval endpoint").
 */
@Component
public class ActionExecutor {

    private final ChaosState chaosState;

    public ActionExecutor(ChaosState chaosState) {
        this.chaosState = chaosState;
    }

    public String execute(String recommendedAction) {
        return switch (recommendedAction) {
            case "reset_chaos" -> {
                chaosState.reset();
                yield "Reset chaos parameters (latency=0ms, error rate=0%) — real action executed.";
            }
            case "escalate_to_human" -> "Escalated — no automated action taken, a human should investigate.";
            case "no_action" -> "No action taken — agent assessed this as not requiring intervention.";
            default -> throw new IllegalArgumentException("Unknown or unsafe action: " + recommendedAction);
        };
    }
}
