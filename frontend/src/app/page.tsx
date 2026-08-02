"use client";

import { useEffect, useState } from "react";
import styles from "./page.module.css";
import {
  approveIncident,
  dismissIncident,
  getStatus,
  Incident,
  injectErrorRate,
  injectLatency,
  listIncidents,
  resetChaos,
  Status,
} from "@/lib/api";

const SEVERITY_COLORS: Record<string, string> = {
  critical: "#d1273f",
  high: "#e2622b",
  medium: "#c9971c",
  low: "#3a8f5b",
};

export default function Home() {
  const [status, setStatus] = useState<Status | null>(null);
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function refresh() {
    try {
      const [s, i] = await Promise.all([getStatus(), listIncidents()]);
      setStatus(s);
      setIncidents(i);
      setError(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not reach backend");
    }
  }

  useEffect(() => {
    // Both the initial load and the poll go through a callback (not a direct
    // call in the effect body) so state updates happen via a callback
    // function, not synchronously during the effect — see react-hooks/set-state-in-effect.
    const initialLoad = setTimeout(refresh, 0);
    const interval = setInterval(refresh, 2500);
    return () => {
      clearTimeout(initialLoad);
      clearInterval(interval);
    };
  }, []);

  async function runAction(action: () => Promise<unknown>) {
    setBusy(true);
    try {
      await action();
      await refresh();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Action failed");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className={styles.page}>
      <main className={styles.main}>
        <h1 className={styles.title}>AI Incident Response Copilot</h1>
        <p className={styles.subtitle}>
          A real Spring Boot service monitors its own real Micrometer metrics. Inject real
          chaos below and watch the agent detect it, investigate with real tool calls, and
          propose an action — which only ever executes if you approve it.
        </p>

        {error && <div className={styles.error}>{error}</div>}

        <div className={styles.statusCard}>
          <div className={styles.statusRow}>
            <span>Requests (2s window): {status?.requestCountInWindow ?? "-"}</span>
            <span>Avg latency: {status?.avgLatencyMsInWindow.toFixed(1) ?? "-"} ms</span>
            <span>Error rate: {status ? (status.errorRate * 100).toFixed(0) : "-"}%</span>
          </div>
          <div className={styles.statusRow}>
            <span>
              Chaos: +{status?.chaosExtraLatencyMs ?? 0}ms latency, {status ? (status.chaosErrorRate * 100).toFixed(0) : 0}% error rate
            </span>
            <span>Historical incidents cached: {status?.historicalIncidentCacheSize ?? 0}</span>
          </div>
        </div>

        <div className={styles.chaosRow}>
          <button className={styles.chaosButton} disabled={busy} onClick={() => runAction(() => injectLatency(400))}>
            Inject 400ms latency
          </button>
          <button className={styles.chaosButton} disabled={busy} onClick={() => runAction(() => injectErrorRate(0.7))}>
            Inject 70% error rate
          </button>
          <button className={styles.resetButton} disabled={busy} onClick={() => runAction(() => resetChaos())}>
            Reset chaos
          </button>
        </div>

        <h2 className={styles.sectionTitle}>Incidents</h2>
        {incidents.length === 0 && <p className={styles.empty}>No incidents yet — inject some chaos above.</p>}

        <ul className={styles.incidentList}>
          {incidents.map((incident) => (
            <li key={incident.id} className={styles.incidentCard}>
              <div className={styles.incidentHeader} onClick={() => setExpandedId(expandedId === incident.id ? null : incident.id)}>
                <span className={styles.severityBadge} style={{ backgroundColor: SEVERITY_COLORS[incident.severity] ?? "#6b7280" }}>
                  {incident.severity}
                </span>
                <span className={styles.category}>{incident.category}</span>
                <span className={styles.rootCause}>{incident.rootCause}</span>
                <span className={styles.statusTag}>{incident.status}</span>
              </div>

              {expandedId === incident.id && (
                <div className={styles.incidentDetail}>
                  <p className={styles.summary}>{incident.summary}</p>

                  <div className={styles.traceLabel}>Anomalies detected</div>
                  <ul className={styles.traceList}>
                    {incident.anomalySummaries.map((a, i) => (
                      <li key={i}>{a}</li>
                    ))}
                  </ul>

                  <div className={styles.traceLabel}>Agent reasoning trace</div>
                  <ul className={styles.traceList}>
                    {incident.reasoningTrace.map((t, i) => (
                      <li key={i}>{t}</li>
                    ))}
                  </ul>

                  <div className={styles.actionRow}>
                    <span>
                      Recommended: <strong>{incident.recommendedAction}</strong> (confidence {(incident.confidence * 100).toFixed(0)}%)
                    </span>
                    {incident.status === "PENDING_APPROVAL" && (
                      <div className={styles.approvalButtons}>
                        <button
                          className={styles.approveButton}
                          disabled={busy}
                          onClick={() => runAction(() => approveIncident(incident.id))}
                        >
                          Approve
                        </button>
                        <button
                          className={styles.dismissButton}
                          disabled={busy}
                          onClick={() => runAction(() => dismissIncident(incident.id))}
                        >
                          Dismiss
                        </button>
                      </div>
                    )}
                    {incident.actionResult && <div className={styles.actionResult}>{incident.actionResult}</div>}
                  </div>

                  <div className={styles.tokens}>
                    {incident.inputTokens} in / {incident.outputTokens} out tokens
                  </div>
                </div>
              )}
            </li>
          ))}
        </ul>
      </main>
    </div>
  );
}
