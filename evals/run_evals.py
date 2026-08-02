#!/usr/bin/env python3
"""Eval driver for the AI Incident Response Copilot.

Drives the ALREADY-RUNNING Spring Boot app over HTTP: for each scenario,
resets chaos, injects a specific real fault, polls for a new incident report,
and checks whether the agent's root-cause category matches ground truth
(which we know exactly, because we injected the specific fault ourselves).

This is a plain-stdlib Python HTTP client acting as a test harness against a
real Java service — the same relationship a load-testing tool has to the
service it drives, not part of the application itself.

Requires the backend running separately (`mvn spring-boot:run`) with a
personal ANTHROPIC_API_KEY configured — this project has no fallback tier
either, same as projects 2 and 3.

Run with: python3 run_evals.py [--base-url http://localhost:8423]
"""

from __future__ import annotations

import argparse
import json
import time
import urllib.request
from pathlib import Path

SCENARIOS_PATH = Path(__file__).parent / "scenarios.json"
REPORTS_DIR = Path(__file__).parent / "reports"
DOCS_REPORT_PATH = Path(__file__).parents[1] / "docs" / "eval-report.md"

POLL_TIMEOUT_S = 90
POLL_INTERVAL_S = 3
SETTLE_TIME_S = 5


def http_get(url: str) -> dict:
    with urllib.request.urlopen(url, timeout=10) as resp:
        return json.loads(resp.read())


def http_post(url: str, body: dict | None = None) -> dict:
    data = json.dumps(body).encode() if body is not None else b""
    req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=10) as resp:
        return json.loads(resp.read())


def reset_chaos(base_url: str) -> None:
    http_post(f"{base_url}/api/chaos/reset")


def inject_chaos(base_url: str, scenario: dict) -> None:
    if scenario["chaosType"] == "latency":
        http_post(f"{base_url}/api/chaos/latency", {"ms": scenario["chaosValue"]})
    else:
        http_post(f"{base_url}/api/chaos/error-rate", {"rate": scenario["chaosValue"]})


def run_scenario(base_url: str, scenario: dict) -> dict:
    reset_chaos(base_url)
    time.sleep(SETTLE_TIME_S)
    baseline_ids = {i["id"] for i in http_get(f"{base_url}/api/incidents")}

    inject_chaos(base_url, scenario)

    deadline = time.time() + POLL_TIMEOUT_S
    new_incident = None
    while time.time() < deadline:
        time.sleep(POLL_INTERVAL_S)
        current = http_get(f"{base_url}/api/incidents")
        fresh = [i for i in current if i["id"] not in baseline_ids]
        if fresh:
            new_incident = fresh[0]
            break

    reset_chaos(base_url)

    if new_incident is None:
        return {"id": scenario["id"], "detected": False, "predicted_category": None, "correct": False}

    correct = new_incident["category"] == scenario["expectedCategory"]
    return {
        "id": scenario["id"],
        "detected": True,
        "predicted_category": new_incident["category"],
        "expected_category": scenario["expectedCategory"],
        "recommended_action": new_incident["recommendedAction"],
        "correct": correct,
    }


def write_markdown_report(results: list[dict] | None, timestamp: str) -> None:
    if results is None or all(not r["detected"] for r in results):
        DOCS_REPORT_PATH.write_text(
            "# Eval Report\n\n"
            f"Generated: {timestamp}\n\n"
            "_Skipped or no incidents detected — this project has no fallback tier either. "
            "Confirm the backend is running with a personal ANTHROPIC_API_KEY configured, "
            "then rerun `python3 evals/run_evals.py`.\n"
        )
        return

    n = len(results)
    detected = sum(1 for r in results if r["detected"])
    correct = sum(1 for r in results if r["correct"])
    lines = [
        "# Eval Report",
        "",
        f"Generated: {timestamp}",
        "",
        "## Root-cause classification accuracy (controlled real fault injection)",
        "",
        f"- Scenarios: {n} (real chaos injected via /api/chaos, ground truth known exactly)",
        f"- Detection rate: **{detected}/{n}**",
        f"- Root-cause category accuracy (of detected): **{correct}/{detected if detected else 1}**",
        "",
        "| Scenario | Detected | Predicted | Expected | Correct |",
        "|---|---|---|---|---|",
    ]
    for r in results:
        lines.append(
            f"| {r['id']} | {r['detected']} | {r.get('predicted_category', '-')} | "
            f"{r.get('expected_category', '-')} | {r['correct']} |"
        )
    lines.append("")
    DOCS_REPORT_PATH.write_text("\n".join(lines))


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://localhost:8423")
    args = parser.parse_args()

    with open(SCENARIOS_PATH) as f:
        scenarios = json.load(f)

    timestamp = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime()) + "Z"

    try:
        http_get(f"{args.base_url}/api/status")
    except Exception as exc:
        print(f"Cannot reach backend at {args.base_url}: {exc}")
        print("Start it with: cd backend && mvn spring-boot:run")
        write_markdown_report(None, timestamp)
        return

    results = []
    for scenario in scenarios:
        print(f"[eval] {scenario['id']} ({scenario['chaosType']}={scenario['chaosValue']})...")
        result = run_scenario(args.base_url, scenario)
        print(f"       -> {result}")
        results.append(result)

    REPORTS_DIR.mkdir(exist_ok=True)
    report_path = REPORTS_DIR / f"{timestamp.replace(':', '')}.json"
    report_path.write_text(json.dumps(results, indent=2))
    write_markdown_report(results, timestamp)
    print(f"\nReport written to {report_path} and {DOCS_REPORT_PATH}")


if __name__ == "__main__":
    main()
