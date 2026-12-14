#!/usr/bin/env python3
"""Generate Stage-2 plots from run-stage2.sh CSVs (data/*.csv).

Writes PNGs into ./plots:
  - p99_vs_rate.png           p99 vs rate for every config, deadline marked
  - answered_vs_rate.png      answered% vs rate, first-fails marked
  - blocking_pool_compare.png answered% and p99 for the two blocking pool sizes
"""
import csv

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
from pathlib import Path

HERE = Path(__file__).resolve().parent.parent
DATA = HERE / "data"
PLOTS = HERE / "plots"
PLOTS.mkdir(exist_ok=True)

CONFIGS = [
    ("blocking-pool100", "Blocking, pool=100"),
    ("blocking-pool200", "Blocking, pool=200"),
    ("virtual", "Virtual threads"),
]
COLORS = {"blocking-pool100": "#1f77b4", "blocking-pool200": "#17becf", "virtual": "#d62728"}
DEADLINE = 300
# Little's-law limits (from the report): R* = POOL / (req_per_search * mean_request_time),
# virtual — the first saturated airline semaphore (LO, limit 20).
LITTLE = {"blocking-pool100": (34, "Little 34/s"), "blocking-pool200": (68, "Little 68/s"),
          "virtual": (285, "airline LO 285/s")}


def load(name):
    rows = []
    with open(DATA / f"{name}.csv") as f:
        for r in csv.DictReader(f):
            rows.append({
                "rate": int(r["rate"]),
                "p50": float(r["p50"]),
                "p99": float(r["p99"]),
                "max": float(r["max"]),
                "late": float(r["late"]),
                "partial": float(r["partial"]),
                "answered": float(r["answered"]),
                "wrong": int(r["wrong"]),
                "orphans": int(r["orphans"]),
                "limit": int(r["limit"]),
                "req": float(r["req"]),
                "threads": int(r["threads"]),
                "holds": int(r["holds"]) == 1,
            })
    return rows


data = {name: load(name) for name, _ in CONFIGS}

# first-fails rate per config (first row where not holds)
first_fails = {}
for name, _ in CONFIGS:
    for r in data[name]:
        if not r["holds"]:
            first_fails[name] = r["rate"]
            break
    else:
        first_fails[name] = None

print("first fails:", first_fails)

# ---------------------------------------------------------------------------
# 1. p99 vs rate
# ---------------------------------------------------------------------------
fig, ax = plt.subplots(figsize=(7.5, 5))
ax.axhline(DEADLINE, color="#888888", ls="--", lw=1)
ax.text(max(max(r["rate"] for r in data[n]) for n, _ in CONFIGS), DEADLINE + 3,
        "deadline 300 ms", ha="right", color="#555555", fontsize=9)
for name, label in CONFIGS:
    rows = sorted(data[name], key=lambda r: r["rate"])
    xs = [r["rate"] for r in rows]
    ys = [r["p99"] for r in rows]
    ax.plot(xs, ys, "-o", color=COLORS[name], label=label)
ax.set_xlabel("rate, searches/s")
ax.set_ylabel("p99 latency, ms")
ax.set_title("Stage 2: p99 latency vs load")
ax.grid(True, alpha=0.3)
ax.legend()
fig.tight_layout()
fig.savefig(PLOTS / "p99_vs_rate.png", dpi=150)
plt.close(fig)

# ---------------------------------------------------------------------------
# 2. answered% vs rate, with first-fails and Little's-law limits marked
# ---------------------------------------------------------------------------
fig, ax = plt.subplots(figsize=(7.5, 5))
ax.axhline(98, color="#888888", ls="--", lw=1)
ax.text(370, 98.5, "threshold 98 %", ha="right", color="#555555", fontsize=9)
for name, label in CONFIGS:
    rows = sorted(data[name], key=lambda r: r["rate"])
    xs = [r["rate"] for r in rows]
    ys = [r["answered"] for r in rows]
    ax.plot(xs, ys, "-o", color=COLORS[name], label=label)
    if first_fails[name] is not None:
        ax.axvline(first_fails[name], color=COLORS[name], ls=":", lw=1, alpha=0.7)
        ax.text(first_fails[name] - 2, 96, f"fails {first_fails[name]}",
                color=COLORS[name], fontsize=8, rotation=90, va="top", ha="right")
# Little's-law limits (hardcoded from the report)
for name, (x, text) in LITTLE.items():
    ax.axvline(x, color="#000000", ls="--", lw=1.2, alpha=0.6)
    ax.text(x - 2, 60.5, text, color="#000000", fontsize=8, rotation=90,
            ha="right", va="bottom", alpha=0.7)
ax.set_xlabel("rate, searches/s")
ax.set_ylabel("answered, %")
ax.set_ylim(60, 100.8)
ax.set_title("Stage 2: answered% vs load (dotted = first fails, dashed = Little's law)")
ax.grid(True, alpha=0.3)
ax.legend(loc="center", framealpha=0.95)
fig.tight_layout()
fig.savefig(PLOTS / "answered_vs_rate.png", dpi=150)
plt.close(fig)

# ---------------------------------------------------------------------------
# 3. blocking pool-size comparison
# ---------------------------------------------------------------------------
fig, axes = plt.subplots(1, 2, figsize=(12, 4.5), sharex=True)
for name in ("blocking-pool100", "blocking-pool200"):
    rows = sorted(data[name], key=lambda r: r["rate"])
    xs = [r["rate"] for r in rows]
    label = "pool=" + name.split("pool", 1)[1]
    axes[0].plot(xs, [r["answered"] for r in rows], "-o", color=COLORS[name], label=label)
    axes[1].plot(xs, [r["p99"] for r in rows], "-o", color=COLORS[name], label=label)
axes[0].axhline(98, color="#888888", ls="--", lw=1)
for name in ("blocking-pool100", "blocking-pool200"):
    x, _ = LITTLE[name]
    axes[0].axvline(x, color=COLORS[name], ls="--", lw=1.2, alpha=0.6)
    axes[0].text(x - 1, 60.4, f"Little {x}", color=COLORS[name], fontsize=8,
                 rotation=90, ha="right", va="bottom")
axes[0].set_ylim(60, 100.8)
axes[0].set_title("answered %")
axes[0].set_ylabel("answered, %")
axes[1].axhline(DEADLINE, color="#888888", ls="--", lw=1)
axes[1].set_title("p99 latency, ms")
for ax in axes:
    ax.set_xlabel("rate, searches/s")
    ax.grid(True, alpha=0.3)
    ax.legend()
fig.suptitle("Stage 2: blocking pool size comparison (dashed = Little's law)")
fig.tight_layout()
fig.savefig(PLOTS / "blocking_pool_compare.png", dpi=150)
plt.close(fig)

print("plots written to", PLOTS)
