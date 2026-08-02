const API_BASE = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8423";

export interface Status {
  requestCountInWindow: number;
  errorCountInWindow: number;
  avgLatencyMsInWindow: number;
  errorRate: number;
  chaosExtraLatencyMs: number;
  chaosErrorRate: number;
  historicalIncidentCacheSize: number;
}

export interface Incident {
  id: string;
  createdAtMs: number;
  anomalySummaries: string[];
  reasoningTrace: string[];
  rootCause: string;
  category: string;
  severity: string;
  recommendedAction: string;
  confidence: number;
  summary: string;
  inputTokens: number;
  outputTokens: number;
  status: "PENDING_APPROVAL" | "ACTION_EXECUTED" | "DISMISSED";
  actionResult?: string | null;
}

async function getJson<T>(path: string): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`);
  if (!res.ok) throw new Error(`GET ${path} failed with ${res.status}`);
  return res.json() as Promise<T>;
}

async function postJson<T>(path: string, body?: unknown): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, {
    method: "POST",
    headers: body ? { "Content-Type": "application/json" } : undefined,
    body: body ? JSON.stringify(body) : undefined,
  });
  if (!res.ok) {
    const text = await res.text().catch(() => "");
    throw new Error(`POST ${path} failed with ${res.status}: ${text}`);
  }
  return res.json() as Promise<T>;
}

export const getStatus = () => getJson<Status>("/api/status");
export const listIncidents = () => getJson<Incident[]>("/api/incidents");
export const injectLatency = (ms: number) => postJson("/api/chaos/latency", { ms });
export const injectErrorRate = (rate: number) => postJson("/api/chaos/error-rate", { rate });
export const resetChaos = () => postJson("/api/chaos/reset");
export const approveIncident = (id: string) => postJson<{ id: string; result: string }>(`/api/incidents/${id}/approve`);
export const dismissIncident = (id: string) => postJson<{ id: string; status: string }>(`/api/incidents/${id}/dismiss`);
