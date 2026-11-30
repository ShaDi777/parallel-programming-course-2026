#!/usr/bin/env python3
"""Generate Stage-1 plots from the CSVs produced by run-stage1.sh.

Reads ./data/{speedup,threshold,threadtime}.csv and writes PNGs into ./plots:
  - threshold_<Q>.png  time vs task-size, pool and forkjoin on the same plot
  - speedup_<Q>.png    speedup vs threads at each version's best task-size
  - work_per_thread_<Q>.png  per-thread busy time, pool vs forkjoin
Also prints the median/speedup summary used for the report.
"""
import statistics
from collections import defaultdict
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

HERE = Path(__file__).resolve().parent.parent   # report/stage-1
DATA = HERE / "data"
PLOTS = HERE / "plots"
PLOTS.mkdir(exist_ok=True)

QUERIES = ["Q1", "Q2", "Q6", "Q11"]
IMPLS = [("pool", "Pool (manual)"), ("forkjoin", "Fork/Join")]
COLORS = {"pool": "#1f77b4", "forkjoin": "#d62728"}


def load(name):
    path = DATA / name
    if not path.exists():
        raise SystemExit(f"missing {path}")
    with open(path) as f:
        return list(__import__("csv").DictReader(f))


def medians(rows, key):
    groups = defaultdict(list)
    for r in rows:
        groups[key(r)].append(float(r["ms"]))
    return {k: statistics.median(v) for k, v in groups.items()}


# ---------------------------------------------------------------------------
# 1. Threshold sweep: time vs task-size, both versions per query
# ---------------------------------------------------------------------------
thr = load("threshold.csv")
thr_med = medians(thr, lambda r: (r["impl"], int(r["taskSize"]), r["query"]))
print("=== threshold (median ms) ===")
for q in QUERIES:
    fig, ax = plt.subplots(figsize=(7, 5))
    for impl, name in IMPLS:
        ts = sorted({t for (i, t, qq) in thr_med if i == impl and qq == q})
        ys = [thr_med[(impl, t, q)] for t in ts]
        ax.semilogx(ts, ys, "-o", color=COLORS[impl], label=name)
    ax.set_xlabel("task-size (log scale)")
    ax.set_ylabel("query time, ms (median)")
    ax.set_title(f"{q}: time vs task-size (P threads)")
    ax.grid(True, which="both", alpha=0.3)
    ax.legend()
    fig.tight_layout()
    fig.savefig(PLOTS / f"threshold_{q}.png", dpi=150)
    plt.close(fig)
    print(f"  {q}:", {impl: {t: round(thr_med[(impl, t, q)])
                              for t in sorted({x[1] for x in thr_med if x[0] == impl and x[2] == q})}
                       for impl, _ in IMPLS})

# best task-size per version, taken from the speedup sweep rows (constant there)
sp = load("speedup.csv")
best_ts = {impl: int(next(r["taskSize"] for r in sp if r["impl"] == impl))
           for impl, _ in IMPLS}
print("\nbest task-size per version (used in speedup & thread-time):", best_ts)

# ---------------------------------------------------------------------------
# 2. Speedup vs threads at best task-size
# ---------------------------------------------------------------------------
sp_med = medians(sp, lambda r: (r["impl"], int(r["threads"]), r["query"]))
seq = {q: sp_med[("seq", 1, q)] for q in QUERIES}
max_threads = max(int(r["threads"]) for r in sp)
ideal = np.linspace(1, max_threads + 1, 200)

print("\n=== speedup (median ms / speedup) ===")
for q in QUERIES:
    threads = sorted({int(r["threads"]) for r in sp if r["query"] == q})
    fig, ax = plt.subplots(figsize=(7, 5))
    ax.plot(ideal, ideal, "--", color="#888888", label="ideal (y = x)")
    for impl, name in IMPLS:
        ys = [seq[q] / sp_med[(impl, t, q)] for t in threads]
        ax.plot(threads, ys, "-o", color=COLORS[impl],
                label=f"{name} (task-size={best_ts[impl]})")
    ax.set_xlabel("threads")
    ax.set_ylabel("speedup vs sequential")
    ax.set_title(f"{q} speedup vs threads (seq = {seq[q]:.0f} ms)")
    ax.axhline(1.0, color="#bbbbbb", lw=0.8)
    ax.axvline(10, color="#bbbbbb", lw=0.8, ls=":")
    ax.grid(True, which="both", alpha=0.3)
    ax.legend()
    ax.set_xticks(threads)
    fig.tight_layout()
    fig.savefig(PLOTS / f"speedup_{q}.png", dpi=150)
    plt.close(fig)
    print(f"  {q} seq={seq[q]:.0f}ms")
    for impl, _ in IMPLS:
        for t in threads:
            print(f"    {impl:9s} t={t:2d} {sp_med[(impl,t,q)]:6.0f}ms "
                  f"{seq[q]/sp_med[(impl,t,q)]:.2f}x")

# ---------------------------------------------------------------------------
# 3. Work per thread at best task-size, one plot per query
#    threadtime.csv holds several repeats (one run per row-group, identifiable
#    by its queryMs). The per-thread distribution of the MEDIAN run is plotted:
#    a self-consistent single run, not a mix of different runs.
# ---------------------------------------------------------------------------
tt = load("threadtime.csv")
print("\n=== thread busy time (ms, distribution of the median run) ===")
for q in QUERIES:
    fig, axes = plt.subplots(1, 2, figsize=(12, 5), sharey=True)
    for ax, (impl, name) in zip(axes, IMPLS):
        rows = [r for r in tt if r["impl"] == impl and r["query"] == q]
        # each repeat is one row-group with the same queryMs
        runs = defaultdict(list)
        for r in rows:
            runs[r["queryMs"]].append(r)
        median_qms = statistics.median(float(k) for k in runs)
        run_rows = runs[min(runs, key=lambda k: abs(float(k) - median_qms))]
        threads_seen = {r["thread"] for r in run_rows}
        thread_list = sorted(threads_seen, key=lambda n: -max(
            float(r["busyMs"]) for r in run_rows if r["thread"] == n))
        busy = [max(float(r["busyMs"]) for r in run_rows if r["thread"] == n)
                for n in thread_list]
        bars = ax.bar(range(len(busy)), busy, color=COLORS[impl])
        ax.set_title(f"{name} (task-size={best_ts[impl]})")
        ax.set_xticks(range(len(busy)))
        ax.set_xticklabels([n.split("-")[-1] for n in thread_list],
                           rotation=90, fontsize=8)
        ax.grid(True, axis="y", alpha=0.3)
        for b, v in zip(bars, busy):
            ax.text(b.get_x() + b.get_width() / 2, v, f"{v:.0f}",
                    ha="center", va="bottom", fontsize=7)
        print(f"  {q} {impl:9s} run={median_qms:.0f}ms min={min(busy)}ms max={max(busy)}ms "
              f"ratio={max(busy)/max(min(busy),1):.2f}")
    axes[0].set_ylabel("busy time per thread, ms")
    fig.suptitle(f"{q}: per-thread busy time at P threads")
    fig.tight_layout()
    fig.savefig(PLOTS / f"work_per_thread_{q}.png", dpi=150)
    plt.close(fig)

print("\nplots written to", PLOTS)