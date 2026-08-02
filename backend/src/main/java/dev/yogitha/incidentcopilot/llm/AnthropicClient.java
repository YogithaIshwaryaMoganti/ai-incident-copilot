package dev.yogitha.incidentcopilot.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Calls Anthropic's Messages API directly over HTTP — no official Anthropic
 * Java SDK exists on Maven Central (confirmed via search.maven.org while
 * planning this project), and the point of this project is a Java-native
 * agent, not a wrapper. This is the only LLM-calling code in the whole
 * portfolio written against the raw REST protocol rather than a client SDK.
 */
@Component
public class AnthropicClient implements LLMClient {

    private static final String API_URL = "https://api.anthropic.com/v1/messages";
    private static final String ANTHROPIC_VERSION = "2023-06-01";

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final String apiKey;
    private final String model;

    public AnthropicClient(
            @Value("${incident-copilot.anthropic-api-key}") String apiKey,
            @Value("${incident-copilot.anthropic-model}") String model) {
        this.apiKey = apiKey;
        this.model = model;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public ModelTurn createTurn(String system, List<Map<String, Object>> messages, List<Map<String, Object>> tools, int maxTokens) {
        if (!isConfigured()) {
            throw new IllegalStateException(
                    "ANTHROPIC_API_KEY is not set. Copy .env.example to .env (or export it) with your own "
                            + "personal Anthropic API key (console.anthropic.com).");
        }
        try {
            Map<String, Object> body = Map.of(
                    "model", model,
                    "max_tokens", maxTokens,
                    "system", system,
                    "messages", messages,
                    "tools", tools);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .timeout(Duration.ofSeconds(60))
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", ANTHROPIC_VERSION)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new RuntimeException("Anthropic API returned HTTP " + response.statusCode() + ": " + response.body());
            }
            return parseResponse(response.body());
        } catch (java.io.IOException | InterruptedException e) {
            throw new RuntimeException("Failed to call Anthropic API", e);
        }
    }

    private ModelTurn parseResponse(String responseBody) throws java.io.IOException {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode contentArray = root.get("content");

        StringBuilder text = new StringBuilder();
        List<ToolCall> toolCalls = new ArrayList<>();
        List<Map<String, Object>> rawContent = new ArrayList<>();

        for (JsonNode block : contentArray) {
            rawContent.add(objectMapper.convertValue(block, Map.class));
            String type = block.get("type").asText();
            if ("text".equals(type)) {
                text.append(block.get("text").asText());
            } else if ("tool_use".equals(type)) {
                String id = block.get("id").asText();
                String name = block.get("name").asText();
                Map<String, Object> input = objectMapper.convertValue(block.get("input"), Map.class);
                toolCalls.add(new ToolCall(id, name, input));
            }
        }

        String stopReason = root.get("stop_reason").isNull() ? "unknown" : root.get("stop_reason").asText();
        JsonNode usage = root.get("usage");

        return new ModelTurn(
                text.toString(), toolCalls, stopReason, usage.get("input_tokens").asInt(), usage.get("output_tokens").asInt(), rawContent);
    }
}
