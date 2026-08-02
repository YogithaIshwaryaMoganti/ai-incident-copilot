# AI Incident Response Copilot

[![CI](https://github.com/YogithaIshwaryaMoganti/ai-incident-copilot/actions/workflows/ci.yml/badge.svg)](https://github.com/YogithaIshwaryaMoganti/ai-incident-copilot/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

A real, self-monitored Spring Boot service. It exposes real business endpoints, real
Micrometer metrics, and real chaos-injection endpoints that cause genuine degradation. A
scheduled monitor reads its own real metrics, detects real anomalies, and hands off to a
**Java-native** LLM tool-calling agent that investigates and proposes an action — which
only ever executes on an explicit human approval click.

The fourth and last of four portfolio projects — deliberately fills the Java gap left by
the first three (all Python). See [`docs/architecture.md`](docs/architecture.md) for the
full design, including the "monitor a real service it also contains" decision and a real
data-quality bug found and fixed along the way, and
[`docs/eval-report.md`](docs/eval-report.md) for eval status.

## Why this project

- **Everything the agent reasons over is real**, not fabricated: real HTTP endpoints,
  real Thread.sleep-induced latency, real thrown exceptions, real Micrometer metrics,
  real Logback log lines, real historical incidents from GitHub's and Cloudflare's
  public status pages.
- **The agent itself is Java**, not "Java does the plumbing while Python does the AI
  part" — calls Anthropic's API directly over HTTP (no official Java SDK exists on Maven
  Central), the genuine point of this project.
- **A real approval gate**: the recommended action is only ever reachable through the
  explicit `/approve` endpoint. There is no code path that executes it automatically.
- **A real corporate-network gotcha, documented, not hidden**: this dev machine's
  network intercepts TLS (Zscaler) — see "Running on a corporate network" below.

## Current status

Same honest gap as projects 2 and 3 — the agent's core mechanic needs a live LLM call,
with no fallback tier. Verified without any API key:
- Chaos injection genuinely degrades real measured metrics (confirmed live: latency
  chaos moved real max latency from ~20ms to ~307ms; error-rate chaos produced real 47
  failed vs. 106 successful requests).
- The anomaly detector correctly fires on real injected chaos and stays quiet on a
  healthy baseline — confirmed live, including watching the rolling baseline adapt.
- The historical incident clients fetch real data from GitHub's and Cloudflare's public
  status pages (confirmed live: 100 real incidents cached).
- The agent loop's control flow (tool-call-then-report, no-report, 60s cooldown against
  re-triggering on the same ongoing issue) is verified deterministically via a scripted
  fake LLM client — 23 backend tests pass, no live API needed for any of them.
- Backend (Maven/JUnit) and frontend (Next.js) both build/lint/test clean; the full
  system runs end-to-end and gracefully reports "ANTHROPIC_API_KEY is not set" when
  triggered without one, rather than crashing.

Pending a personal `ANTHROPIC_API_KEY`: a real investigated incident, and real
root-cause classification accuracy from `evals/run_evals.py`.

## Running it locally

### Backend

```bash
cd backend
cp ../.env.example .env   # add your OWN personal Anthropic API key
export ANTHROPIC_API_KEY=...  # Spring reads it directly from the environment
mvn test                   # unit tests — no live API needed
mvn spring-boot:run        # starts on :8423
```

### Frontend

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:3000, click "Inject 400ms latency" or "Inject 70% error rate",
and watch the dashboard for a new incident within ~10-20 seconds.

### Running the evals

With the backend running (and a real key configured):

```bash
python3 evals/run_evals.py
```

Drives the running service over HTTP: injects six controlled real faults with known
ground truth, polls for the agent's report, and checks root-cause classification
accuracy.

### Running on a corporate network

If you're on a network with TLS-intercepting security software (Zscaler, etc.), Java's
default trust store won't trust its root CA and live calls (Statuspage APIs, Anthropic)
will fail with `PKIX path building failed`. Fix: export your corporate root CA and
import it into a Java trust store, then point the JVM at it:

```bash
keytool -importcert -noprompt -alias corp-root -file corp-root.pem \
  -keystore ~/.local/java-truststore/cacerts-with-corp-root -storepass changeit
export JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStore=$HOME/.local/java-truststore/cacerts-with-corp-root -Djavax.net.ssl.trustStorePassword=changeit"
```

Not needed on a normal network or in CI (GitHub Actions runners aren't behind such a proxy).

## API

- `GET /api/status` — current metrics window, chaos state, historical incident cache size.
- `POST /api/chaos/latency` `{"ms": 400}` / `POST /api/chaos/error-rate` `{"rate": 0.7}` / `POST /api/chaos/reset`
- `GET /api/incidents` / `GET /api/incidents/{id}`
- `POST /api/incidents/{id}/approve` — the only path that ever executes a real action.
- `POST /api/incidents/{id}/dismiss`

## Project layout

```
docs/                              architecture.md, eval-report.md
backend/src/main/java/.../
  orders/, chaos/                   real business endpoints + real chaos injection
  monitoring/                       MetricsReader, AnomalyDetector, ScheduledMonitor, log ring buffer
  incidents/                        Statuspage client + cache (GitHub/Cloudflare)
  llm/                              raw-HTTP Anthropic client (no SDK exists)
  agent/                            the tool-calling loop, tools, approval-gated executor
  tracing/                          OpenTelemetry Java SDK setup
backend/src/test/                  unit tests, incl. a fake-LLM-client agent loop test
evals/                             controlled real fault-injection scenarios + Python eval driver
frontend/                          Next.js dashboard
```

## License

MIT
