package dev.yogitha.incidentcopilot.llm;

import java.util.List;
import java.util.Map;

public record ModelTurn(
        String text,
        List<ToolCall> toolCalls,
        String stopReason,
        int inputTokens,
        int outputTokens,
        List<Map<String, Object>> rawContent) {}
