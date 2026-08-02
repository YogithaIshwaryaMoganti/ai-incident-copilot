package dev.yogitha.incidentcopilot.incidents;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Integration test against the REAL, live public Statuspage API — not mocked. */
class StatuspageClientTest {

    @Test
    void fetchesRealIncidentsFromGithubStatus() throws Exception {
        StatuspageClient client = new StatuspageClient();
        List<HistoricalIncident> incidents = client.fetch("github", "https://www.githubstatus.com");

        assertThat(incidents).isNotEmpty();
        HistoricalIncident first = incidents.get(0);
        assertThat(first.source()).isEqualTo("github");
        assertThat(first.id()).isNotBlank();
        assertThat(first.name()).isNotBlank();
        assertThat(first.status()).isNotBlank();
    }

    @Test
    void fetchesRealIncidentsFromCloudflareStatus() throws Exception {
        StatuspageClient client = new StatuspageClient();
        List<HistoricalIncident> incidents = client.fetch("cloudflare", "https://www.cloudflarestatus.com");

        assertThat(incidents).isNotEmpty();
        assertThat(incidents.get(0).source()).isEqualTo("cloudflare");
    }
}
