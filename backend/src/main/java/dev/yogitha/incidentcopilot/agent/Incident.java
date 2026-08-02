package dev.yogitha.incidentcopilot.agent;

import java.util.List;

/** Mutable only in {@code status} — everything else is fixed once the agent
 * reports it. Status transitions PENDING_APPROVAL -> (ACTION_EXECUTED | DISMISSED). */
public class Incident {
    public enum Status {
        PENDING_APPROVAL,
        ACTION_EXECUTED,
        DISMISSED
    }

    public final String id;
    public final long createdAtMs;
    public final List<String> anomalySummaries;
    public final List<String> reasoningTrace;
    public final String rootCause;
    public final String category;
    public final String severity;
    public final String recommendedAction;
    public final double confidence;
    public final String summary;
    public final int inputTokens;
    public final int outputTokens;

    private volatile Status status = Status.PENDING_APPROVAL;
    private volatile String actionResult;

    public Incident(
            String id,
            long createdAtMs,
            List<String> anomalySummaries,
            List<String> reasoningTrace,
            String rootCause,
            String category,
            String severity,
            String recommendedAction,
            double confidence,
            String summary,
            int inputTokens,
            int outputTokens) {
        this.id = id;
        this.createdAtMs = createdAtMs;
        this.anomalySummaries = anomalySummaries;
        this.reasoningTrace = reasoningTrace;
        this.rootCause = rootCause;
        this.category = category;
        this.severity = severity;
        this.recommendedAction = recommendedAction;
        this.confidence = confidence;
        this.summary = summary;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
    }

    public Status getStatus() {
        return status;
    }

    public String getActionResult() {
        return actionResult;
    }

    public void markExecuted(String result) {
        this.status = Status.ACTION_EXECUTED;
        this.actionResult = result;
    }

    public void markDismissed() {
        this.status = Status.DISMISSED;
    }
}
