package dev.yogitha.incidentcopilot.agent;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.LoggerContext;
import dev.yogitha.incidentcopilot.incidents.HistoricalIncidentService;
import dev.yogitha.incidentcopilot.llm.LLMClient;
import dev.yogitha.incidentcopilot.llm.ModelTurn;
import dev.yogitha.incidentcopilot.llm.ToolCall;
import dev.yogitha.incidentcopilot.monitoring.AnomalyDetector;
import dev.yogitha.incidentcopilot.monitoring.LatestMetricsHolder;
import dev.yogitha.incidentcopilot.monitoring.LogRingBufferAppender;
import dev.yogitha.incidentcopilot.monitoring.MetricsSnapshot;
import io.opentelemetry.api.OpenTelemetry;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/** Verifies the agent loop's control flow deterministically, via a scripted
 * fake LLM client — no live Anthropic call needed, same pattern used for the
 * two Python agent-loop portfolio projects. */
class IncidentAgentTest {

    private static final List<AnomalyDetector.AnomalyResult> ANOMALIES =
            List.of(new AnomalyDetector.AnomalyResult("latency", "Avg latency spiked", 400.0, 10.0));
    private static final MetricsSnapshot SNAPSHOT = new MetricsSnapshot(System.currentTimeMillis(), 10, 0, 400.0);

    static class FakeLLMClient implements LLMClient {
        private final Deque<ModelTurn> scripted;
        int callCount = 0;

        FakeLLMClient(List<ModelTurn> turns) {
            this.scripted = new ArrayDeque<>(turns);
        }

        @Override
        public ModelTurn createTurn(String system, List<Map<String, Object>> messages, List<Map<String, Object>> tools, int maxTokens) {
            callCount++;
            return scripted.poll();
        }
    }

    private IncidentAgent buildAgent(LLMClient llm) {
        LogRingBufferAppender logAppender = new LogRingBufferAppender();
        logAppender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        logAppender.start();
        return new IncidentAgent(
                llm,
                new LatestMetricsHolder(),
                logAppender,
                new HistoricalIncidentService(),
                new IncidentStore(),
                OpenTelemetry.noop().getTracer("test"));
    }

    @Test
    void toolCallThenSubmitProducesOneIncident() {
        ModelTurn toolCallTurn = new ModelTurn(
                "",
                List.of(new ToolCall("t1", "get_current_metrics", Map.of())),
                "tool_use",
                50,
                10,
                List.of(Map.of("type", "tool_use", "id", "t1", "name", "get_current_metrics", "input", Map.of())));
        ModelTurn submitTurn = new ModelTurn(
                "",
                List.of(new ToolCall(
                        "t2",
                        "submit_incident_report",
                        Map.of(
                                "root_cause", "Injected latency chaos",
                                "category", "latency",
                                "severity", "high",
                                "recommended_action", "reset_chaos",
                                "confidence", 0.9,
                                "summary", "Latency spike matches injected chaos pattern"))),
                "tool_use",
                50,
                10,
                List.of());

        FakeLLMClient fake = new FakeLLMClient(List.of(toolCallTurn, submitTurn));
        IncidentStore store = new IncidentStore();
        IncidentAgent agent = new IncidentAgent(
                fake,
                new LatestMetricsHolder(),
                buildLogAppender(),
                new HistoricalIncidentService(),
                store,
                OpenTelemetry.noop().getTracer("test"));

        agent.onAnomaly(ANOMALIES, SNAPSHOT);

        assertThat(store.listAll()).hasSize(1);
        Incident incident = store.listAll().get(0);
        assertThat(incident.recommendedAction).isEqualTo("reset_chaos");
        assertThat(incident.getStatus()).isEqualTo(Incident.Status.PENDING_APPROVAL);
    }

    @Test
    void noToolCallsProducesNoIncident() {
        ModelTurn noOpTurn = new ModelTurn("Looks fine, no action needed.", List.of(), "end_turn", 20, 5, List.of());
        FakeLLMClient fake = new FakeLLMClient(List.of(noOpTurn));
        IncidentStore store = new IncidentStore();
        IncidentAgent agent = new IncidentAgent(
                fake, new LatestMetricsHolder(), buildLogAppender(), new HistoricalIncidentService(), store, OpenTelemetry.noop().getTracer("test"));

        agent.onAnomaly(ANOMALIES, SNAPSHOT);

        assertThat(store.listAll()).isEmpty();
    }

    @Test
    void cooldownPreventsImmediateReTrigger() {
        ModelTurn noOpTurn = new ModelTurn("No action needed.", List.of(), "end_turn", 20, 5, List.of());
        FakeLLMClient fake = new FakeLLMClient(List.of(noOpTurn, noOpTurn, noOpTurn));
        IncidentAgent agent = buildAgent(fake);

        agent.onAnomaly(ANOMALIES, SNAPSHOT);
        int callsAfterFirst = fake.callCount;
        agent.onAnomaly(ANOMALIES, SNAPSHOT); // should be skipped by cooldown

        assertThat(fake.callCount).isEqualTo(callsAfterFirst);
    }

    private LogRingBufferAppender buildLogAppender() {
        LogRingBufferAppender appender = new LogRingBufferAppender();
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        return appender;
    }
}
