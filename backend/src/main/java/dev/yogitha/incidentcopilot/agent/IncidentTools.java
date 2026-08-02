package dev.yogitha.incidentcopilot.agent;

import java.util.List;
import java.util.Map;

/** Tool schemas (Anthropic tool-use format), built as plain Maps since the
 * request body is assembled generically — see {@code AnthropicClient}. */
public final class IncidentTools {

    private IncidentTools() {}

    public static final List<Map<String, Object>> SCHEMAS = List.of(
            Map.of(
                    "name", "get_current_metrics",
                    "description", "Fetch a fresh real-time read of request latency and error rate for the monitored service.",
                    "input_schema", Map.of("type", "object", "properties", Map.of())),
            Map.of(
                    "name", "get_recent_application_logs",
                    "description", "Fetch the most recent real application log lines, to see what the service itself reported.",
                    "input_schema", Map.of(
                            "type", "object",
                            "properties", Map.of("limit", Map.of("type", "integer", "description", "Max lines to return")))),
            Map.of(
                    "name", "search_historical_incidents",
                    "description", "Search real historical incidents from public status pages (GitHub, Cloudflare) for similar past issues.",
                    "input_schema", Map.of(
                            "type", "object",
                            "properties", Map.of("query", Map.of("type", "string")),
                            "required", List.of("query"))),
            Map.of(
                    "name", "submit_incident_report",
                    "description",
                            "Submit your final incident report. Call this exactly once, when you have enough context. "
                                    + "recommended_action must be one of the three safe, real actions this system can actually take.",
                    "input_schema", Map.of(
                            "type", "object",
                            "properties", Map.of(
                                    "root_cause", Map.of("type", "string"),
                                    "category", Map.of("type", "string", "enum", List.of("latency", "error_rate", "dependency", "resource", "unknown")),
                                    "severity", Map.of("type", "string", "enum", List.of("critical", "high", "medium", "low")),
                                    "recommended_action", Map.of("type", "string", "enum", List.of("reset_chaos", "escalate_to_human", "no_action")),
                                    "confidence", Map.of("type", "number", "minimum", 0, "maximum", 1),
                                    "summary", Map.of("type", "string")),
                            "required", List.of("root_cause", "category", "severity", "recommended_action", "confidence", "summary"))));
}
