package dev.yogitha.incidentcopilot.llm;

import java.util.List;
import java.util.Map;

/**
 * Same dependency-injection pattern used for the Python portfolio projects'
 * {@code LLMClient} Protocol — lets the agent loop's control flow be unit
 * tested with a fake implementation, no live API call required.
 */
public interface LLMClient {
    ModelTurn createTurn(String system, List<Map<String, Object>> messages, List<Map<String, Object>> tools, int maxTokens);
}
