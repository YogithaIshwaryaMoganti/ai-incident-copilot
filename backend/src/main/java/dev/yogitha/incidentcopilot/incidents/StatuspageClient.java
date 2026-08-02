package dev.yogitha.incidentcopilot.incidents;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * Client for the public Statuspage.io API v2 incidents feed
 * (https://developer.statuspage.io/) — used by GitHub, Cloudflare, and many
 * other real companies for their public status pages. Public, unauthenticated,
 * read-only. Confirmed live against githubstatus.com and cloudflarestatus.com.
 */
public class StatuspageClient {

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Payload(List<Incident> incidents) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Incident(
            String id,
            String name,
            String status,
            String impact,
            @JsonProperty("started_at") String startedAt,
            @JsonProperty("incident_updates") List<Update> incidentUpdates) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Update(String body) {}

    public List<HistoricalIncident> fetch(String source, String baseUrl) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/v2/incidents.json"))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new RuntimeException("Statuspage fetch failed for " + source + ": HTTP " + response.statusCode());
        }
        Payload payload = objectMapper.readValue(response.body(), Payload.class);
        return payload.incidents().stream().map(incident -> normalize(source, incident)).toList();
    }

    private HistoricalIncident normalize(String source, Incident incident) {
        String summary = incident.incidentUpdates() == null || incident.incidentUpdates().isEmpty()
                ? incident.name()
                : incident.incidentUpdates().get(incident.incidentUpdates().size() - 1).body();
        return new HistoricalIncident(
                source, incident.id(), incident.name(), incident.status(), incident.impact(), incident.startedAt(), summary);
    }
}
