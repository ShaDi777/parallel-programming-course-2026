#!/usr/bin/env python3
"""Pick the best task-size per implementation from a threshold sweep CSV.

Usage: pick_best_task_size.py threshold.csv <query-numbers...>
e.g.   pick_best_task_size.py data/threshold.csv 1 2 6

For each impl (pool, forkjoin) it aggregates the median per-query time over the
given (heavy) queries and picks the task-size with the lowest total. Prints two
lines: "pool_ts" then "forkjoin_ts".
"""
import csv
import statistics
import sys
from collections import defaultdict

csv_path = sys.argv[1]
heavy_queries = set()
for a in sys.argv[2:]:
    for q in a.split(","):
        heavy_queries.add(q if q.startswith("Q") else "Q" + q)

med = defaultdict(list)  # (impl, taskSize, query) -> list of ms
with open(csv_path) as f:
    for r in csv.DictReader(f):
        if r["query"] in heavy_queries:
            med[(r["impl"], int(r["taskSize"]), r["query"])].append(float(r["ms"]))

median = {k: statistics.median(v) for k, v in med.items()}

best = {}
for impl in ("pool", "forkjoin"):
    totals = defaultdict(float)
    for (i, ts, q), m in median.items():
        if i == impl:
            totals[ts] += m
    best[impl] = min(totals, key=totals.get)
    print(best[impl])