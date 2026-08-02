package dev.yogitha.incidentcopilot.agent;

import dev.yogitha.incidentcopilot.incidents.HistoricalIncident;
import dev.yogitha.incidentcopilot.incidents.HistoricalIncidentService;
import dev.yogitha.incidentcopilot.llm.LLMClient;
import dev.yogitha.incidentcopilot.llm.ModelTurn;
import dev.yogitha.incidentcopilot.llm.ToolCall;
import dev.yogitha.incidentcopilot.monitoring.AnomalyDetector;
import dev.yogitha.incidentcopilot.monitoring.AnomalyListener;
import dev.yogitha.incidentcopilot.monitoring.LogRingBufferAppender;
import dev.yogitha.incidentcopilot.monitoring.LatestMetricsHolder;
import dev.yogitha.incidentcopilot.monitoring.MetricsSnapshot;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Multi-turn tool-calling agent — a genuinely different agentic shape from
 * the rest of the portfolio: triggered by real anomalous metrics (not a user
 * query), reasons over live/noisy signals, and its only reachable "action"
 * is producing a report that a human must separately approve before anything
 * real happens (see {@code ActionExecutor}, {@code IncidentController}).
 */
@Component
public class IncidentAgent implements AnomalyListener {

    private static final Logger log = LoggerFactory.getLogger(IncidentAgent.class);
    private static final int MAX_TURNS = 6;
    private static final long COOLDOWN_MS = 60_000;

    private static final String SYSTEM_PROMPT =
            "You are an incident response copilot for a real running service. You have been triggered by a "
                    + "real detected anomaly in request latency or error rate. Investigate using the available tools "
                    + "before concluding — check current metrics and recent logs, and search historical incidents for "
                    + "similar patterns. When you have enough context, call submit_incident_report exactly once with "
                    + "your root cause hypothesis, severity, and a recommended action. Only recommend 'reset_chaos' if "
                    + "the evidence suggests this is the kind of transient injected/synthetic degradation that a reset "
                    + "would fix; otherwise recommend 'escalate_to_human'. Be specific and cite the actual numbers/logs "
                    + "you observed, not generic statements.";

    private final LLMClient llmClient;
    private final LatestMetricsHolder latestMetricsHolder;
    private final LogRingBufferAppender logAppender;
    private final HistoricalIncidentService historicalIncidentService;
    private final IncidentStore incidentStore;
    private final Tracer tracer;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile long cooldownUntilMs = 0;

    public IncidentAgent(
            LLMClient llmClient,
            LatestMetricsHolder latestMetricsHolder,
            LogRingBufferAppender logAppender,
            HistoricalIncidentService historicalIncidentService,
            IncidentStore incidentStore,
            Tracer tracer) {
        this.llmClient = llmClient;
        this.latestMetricsHolder = latestMetricsHolder;
        this.logAppender = logAppender;
        this.historicalIncidentService = historicalIncidentService;
        this.incidentStore = incidentStore;
        this.tracer = tracer;
    }

    @Override
    public void onAnomaly(List<AnomalyDetector.AnomalyResult> anomalies, MetricsSnapshot snapshot) {
        long now = System.currentTimeMillis();
        if (now < cooldownUntilMs) {
            return; // an incident for this ongoing issue was already reported recently
        }
        if (!running.compareAndSet(false, true)) {
            return; // an investigation is already in flight
        }
        try {
            investigate(anomalies, snapshot);
        } catch (Exception e) {
            log.error("Incident agent investigation failed: {}", e.getMessage(), e);
        } finally {
            cooldownUntilMs = System.currentTimeMillis() + COOLDOWN_MS;
            running.set(false);
        }
    }

    private void investigate(List<AnomalyDetector.AnomalyResult> anomalies, MetricsSnapshot snapshot) {
        Span rootSpan = tracer.spanBuilder("incident_investigation").startSpan();
        List<String> reasoningTrace = new ArrayList<>();
        try {
            List<Map<String, Object>> messages = new ArrayList<>();
            messages.add(Map.of("role", "user", "content", buildInitialPrompt(anomalies, snapshot)));

            int totalInputTokens = 0;
            int totalOutputTokens = 0;

            for (int turnIndex = 0; turnIndex < MAX_TURNS; turnIndex++) {
                Span turnSpan = tracer.spanBuilder("turn_" + turnIndex).setParent(io.opentelemetry.context.Context.current().with(rootSpan)).startSpan();
                ModelTurn turn;
                try {
                    turn = llmClient.createTurn(SYSTEM_PROMPT, messages, IncidentTools.SCHEMAS, 1500);
                } finally {
                    turnSpan.end();
                }
                totalInputTokens += turn.inputTokens();
                totalOutputTokens += turn.outputTokens();
                messages.add(Map.of("role", "assistant", "content", turn.rawContent()));

                if (turn.toolCalls().isEmpty()) {
                    reasoningTrace.add("Model stopped without a report — treating as no incident.");
                    return;
                }

                Incident finalIncident = null;
                List<Map<String, Object>> toolResults = new ArrayList<>();
                for (ToolCall call : turn.toolCalls()) {
                    if ("submit_incident_report".equals(call.name())) {
                        finalIncident = buildIncident(call.input(), anomalies, reasoningTrace, totalInputTokens, totalOutputTokens);
                        toolResults.add(Map.of("type", "tool_result", "tool_use_id", call.id(), "content", "Report recorded."));
                        continue;
                    }
                    Span toolSpan = tracer.spanBuilder("tool:" + call.name()).startSpan();
                    String result;
                    try {
                        result = executeTool(call.name(), call.input());
                    } catch (Exception e) {
                        result = "Tool failed: " + e.getMessage();
                    } finally {
                        toolSpan.end();
                    }
                    reasoningTrace.add("Called " + call.name() + "(" + call.input() + ") -> " + truncate(result, 300));
                    toolResults.add(Map.of("type", "tool_result", "tool_use_id", call.id(), "content", truncate(result, 4000)));
                }

                if (finalIncident != null) {
                    incidentStore.save(finalIncident);
                    log.warn("Incident reported: {} ({}), recommended action: {}", finalIncident.id, finalIncident.rootCause, finalIncident.recommendedAction);
                    return;
                }
                messages.add(Map.of("role", "user", "content", toolResults));
            }
            reasoningTrace.add("Reached max turns without a final report.");
        } finally {
            rootSpan.end();
        }
    }

    private String executeTool(String name, Map<String, Object> input) {
        return switch (name) {
            case "get_current_metrics" -> {
                MetricsSnapshot fresh = latestMetricsHolder.get();
                yield String.format(
                        "requests=%d errors=%d avgLatencyMs=%.1f errorRate=%.2f%%",
                        fresh.requestCountInWindow(), fresh.errorCountInWindow(), fresh.avgLatencyMsInWindow(), fresh.errorRate() * 100);
            }
            case "get_recent_application_logs" -> {
                int limit = input.get("limit") instanceof Number n ? n.intValue() : 30;
                yield String.join("\n", logAppender.recentLines(limit));
            }
            case "search_historical_incidents" -> {
                String query = String.valueOf(input.get("query"));
                List<HistoricalIncident> results = historicalIncidentService.search(query, 5);
                if (results.isEmpty()) {
                    yield "No matching historical incidents found.";
                }
                yield results.stream()
                        .map(i -> String.format("[%s] %s (%s, impact=%s): %s", i.source(), i.name(), i.status(), i.impact(), truncate(i.summary(), 200)))
                        .reduce("", (a, b) -> a + "\n" + b);
            }
            default -> throw new IllegalArgumentException("Unknown tool: " + name);
        };
    }

    private Incident buildIncident(
            Map<String, Object> report, List<AnomalyDetector.AnomalyResult> anomalies, List<String> reasoningTrace, int inputTokens, int outputTokens) {
        List<String> anomalySummaries = anomalies.stream().map(AnomalyDetector.AnomalyResult::reason).toList();
        return new Incident(
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                anomalySummaries,
                List.copyOf(reasoningTrace),
                String.valueOf(report.get("root_cause")),
                String.valueOf(report.get("category")),
                String.valueOf(report.get("severity")),
                String.valueOf(report.get("recommended_action")),
                report.get("confidence") instanceof Number n ? n.doubleValue() : 0.0,
                String.valueOf(report.get("summary")),
                inputTokens,
                outputTokens);
    }

    private String buildInitialPrompt(List<AnomalyDetector.AnomalyResult> anomalies, MetricsSnapshot snapshot) {
        StringBuilder sb = new StringBuilder("A real anomaly was just detected:\n");
        for (AnomalyDetector.AnomalyResult a : anomalies) {
            sb.append("- ").append(a.category()).append(": ").append(a.reason()).append("\n");
        }
        sb.append(String.format(
                "Triggering window: %d requests, %d errors, avg latency %.1fms\n",
                snapshot.requestCountInWindow(), snapshot.errorCountInWindow(), snapshot.avgLatencyMsInWindow()));
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
