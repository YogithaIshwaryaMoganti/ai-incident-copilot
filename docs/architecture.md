# Architecture

## Overview

A real, self-monitored Spring Boot service: it exposes real business endpoints, real
Micrometer metrics, and real chaos-injection endpoints that cause genuine degradation.
A scheduled monitor reads its own real metrics, detects real anomalies, and hands off to
a Java-native LLM tool-calling agent that investigates and proposes an action — which
only ever executes on an explicit human approval click.

```mermaid
flowchart LR
    subgraph "Spring Boot service (single app)"
        S[Business endpoints /api/orders] --> M[Micrometer MeterRegistry]
        CH[Chaos endpoints] -.injects real degradation.-> S
        MON[Scheduled Monitor] -->|reads real metrics| M
        MON -->|anomaly detected| AG[Incident Agent - Java tool-calling loop]
        AG -->|tool call| GM[get_current_metrics]
        AG -->|tool call| GL[get_recent_application_logs - real Logback ring buffer]
        AG -->|tool call| SH[search_historical_incidents - GitHub/Cloudflare Statuspage APIs]
        AG --> IR[Incident Report + recommended action]
        IR --> APR[/approve endpoint - human gate/]
        APR -->|only on explicit approval| ACT[Execute safe real action]
    end
    AG --> T[Tracer - OpenTelemetry Java SDK]
    subgraph Frontend
        UI[Next.js dashboard] --> API[REST API]
    end
    subgraph Evals
        FI[Controlled chaos scenarios - known ground truth] --> EV[Eval Runner]
        EV --> AG
        EV --> REP[root-cause classification accuracy]
    end
```

## The key design decision: the copilot monitors a real service it also contains

A portfolio project can't get access to someone else's production system. Rather than
fabricate metrics/logs, this project builds one real Spring Boot service that:

1. Exposes real business endpoints (`/api/orders`) with genuine Micrometer/Actuator
   instrumentation (Spring Boot's built-in `http.server.requests` timer — no manual
   metric recording needed).
2. Has chaos endpoints (`/api/chaos/latency`, `/api/chaos/error-rate`) that **actually**
   degrade the service. Verified live: injecting 300ms latency moved the real measured
   max latency from ~20ms to ~307ms; injecting an 80% error rate produced 47 real 5xx
   responses against 106 real 2xx responses in the same window.
3. Contains the monitor/agent logic that watches its own real metrics in-process.

This is a legitimate real-world pattern (embedded self-monitoring), not a shortcut — the
only "staged" part is that a human (or the eval harness) triggers the fault via a chaos
endpoint instead of a real outage happening spontaneously, exactly how real chaos
tooling (Chaos Monkey, Gremlin) works.

## Java-first, not Java-adjacent

The LLM tool-calling agent loop is written in Java, calling Anthropic's Messages API
directly via `java.net.http.HttpClient` (`llm/AnthropicClient.java`) — no official
Anthropic Java SDK exists on Maven Central (confirmed via `search.maven.org` while
planning this project). This is the one project in the portfolio where the agent
reasoning loop itself, not just the surrounding service, is Java — the point of filling
the Java gap left by projects 1-3.

## Components

### Business endpoints + chaos (`orders/`, `chaos/`)
`OrdersController` genuinely sleeps (`Thread.sleep`) for injected latency and genuinely
throws for injected error rate — Spring's auto-instrumentation records the real
resulting timings/status codes. `TrafficGenerator` calls the app's own `/api/orders`
over real HTTP every 300ms (synthetic transaction monitoring, a real SRE practice) so
there's continuous real traffic to observe without needing a human to manually curl the
endpoint.

### Monitor + anomaly detector (`monitoring/`)
`MetricsReader` reads the real cumulative Micrometer `Timer` for `/api/orders` and
computes a delta since its last read — **stateful, so it must only be called from one
place** (`ScheduledMonitor`'s 2s poll). Other callers (the status endpoint, the agent's
`get_current_metrics` tool) read `LatestMetricsHolder` instead — a real bug caught and
fixed during development: an earlier version had the status endpoint calling
`readWindow()` directly, which would have silently corrupted the monitor's own delta
tracking by consuming part of the cumulative counters.

`AnomalyDetector` flags a reading only when it clearly exceeds **both** a relative
threshold (mean + 3σ, or 2× the mean, vs. the service's own rolling baseline) **and** a
hard absolute floor (50ms / 15% error rate) — so a near-zero-variance healthy baseline
never falsely triggers on tiny absolute noise. Verified live: real injected latency
chaos was correctly detected and the baseline correctly adapted over successive polls
(68ms → 410ms → 408ms as the rolling window absorbed the elevated readings).

### Historical incident correlation (`incidents/`)
Real public Statuspage.io API clients for GitHub and Cloudflare status — both official,
documented, unauthenticated, confirmed live (returned 100 real recent incidents across
both sources at last check). Cached and refreshed hourly; the agent's
`search_historical_incidents` tool does simple case-insensitive keyword matching against
this real cache — no embeddings needed for this modest a reference corpus.

### The agent (`agent/`, `llm/`)
`IncidentAgent` implements `AnomalyListener` and is invoked directly by the monitor on a
real detected anomaly — not by a user query, the biggest structural difference from
projects 1-3. Multi-turn tool-calling loop (`get_current_metrics`,
`get_recent_application_logs`, `search_historical_incidents`, terminal
`submit_incident_report`) — same shape as project 2's investigative loop, reimplemented
in Java. A cooldown (60s) and an in-flight guard prevent it from re-investigating the
same ongoing issue on every 2-second poll.

**Tested without a live LLM call**: `IncidentAgentTest` drives the loop with a scripted
fake `LLMClient` (same dependency-injection pattern as the Python projects) to verify
tool-call-then-report, no-tool-calls-means-no-incident, and the cooldown — deterministically.

### Approval gate (`agent/ActionExecutor.java`, `controller/IncidentController.java`)
The recommended action is one of exactly three safe values (`reset_chaos`,
`escalate_to_human`, `no_action`) and is **only reachable** through
`POST /api/incidents/{id}/approve` — there is no code path that executes an action
automatically. This is the equivalent of project 3's structural "never submit"
guarantee, expressed here as "never reachable except through the explicit approval
endpoint," since Java doesn't have as natural a source-scan test for this as project 3's
Python regex scan.

### A real corporate-network gotcha, documented not hidden
This machine's network intercepts TLS via a corporate proxy (Zscaler) for security
scanning — confirmed via `openssl s_client`. Java's default trust store doesn't trust
that proxy's root CA, so live HTTP calls (Statuspage APIs, Anthropic API) fail with
`PKIXPathBuildingFailed` until the corporate root CA is imported into a Java trust store
and passed via `-Djavax.net.ssl.trustStore`. Documented in the README rather than worked
around with an insecure trust-all `TrustManager` — the correct fix for a real enterprise
network, not a workaround to hide.

### Tracing (`tracing/TracingConfig.java`)
Real OpenTelemetry Java SDK spans (`incident_investigation` → `turn_N` → `tool:*`),
exported via the logging exporter — same vendor-neutral choice as the rest of the
portfolio. Scope simplification vs. projects 1/2 (documented, not hidden): rather than
building a separate trace-query REST endpoint, the incident's reasoning trace is
captured directly on the `Incident` record for the frontend — simpler, and sufficient
given this project's scope.

### Evals (`evals/`)
Controlled real fault injection with exactly known ground truth (we injected the fault,
so we know the true category) — six scenarios spanning latency and error-rate faults at
varying severity. The eval driver (`run_evals.py`) is a plain-stdlib Python HTTP client
against the *already-running* Java service — the same relationship a load-testing tool
has to the service it drives, not part of the application. No fallback tier exists here
either (same honest gap as projects 2 and 3) — needs the backend running with a personal
`ANTHROPIC_API_KEY`.

### Frontend (`frontend/`)
Next.js dashboard: live status (polled every 2.5s), chaos trigger buttons (to
reproducibly cause a real incident live in a demo), incident list with expandable
detail (anomalies, reasoning trace, recommended action, confidence), and
Approve/Dismiss buttons — Approve is the only path that ever calls the real action.

## What would change at scale
- **Multi-instance**: `LatestMetricsHolder`/`IncidentStore`/`DedupStore`-equivalent state
  here is all in-process; a real multi-instance deployment needs this in a shared store
  (Redis, a database) instead.
- **Tracing**: swap the logging exporter for a real OTLP collector — one-line change.
- **Action space**: currently three hardcoded safe actions; a real system would need a
  registered-action framework with per-action permission scoping, not a switch statement.
- **Alerting integration**: a real incident copilot would page/notify (PagerDuty, Slack)
  rather than only surfacing in a dashboard the human has to be looking at.
