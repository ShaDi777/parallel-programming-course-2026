#!/usr/bin/env python3
"""Query the airline mock's STATS and list airlines pinned at their request limit."""
import json
import socket
import sys
from pathlib import Path

CONF = Path(__file__).resolve().parent.parent / "../../data/airlines.conf"

conf = {}
for line in CONF.read_text().splitlines():
    p = line.split()
    if len(p) == 7:
        conf[p[0]] = int(p[1])

s = socket.create_connection(("127.0.0.1", 7700), timeout=5)
s.sendall(b"STATS\n")
d = json.loads(s.makefile().readline())
s.close()
mx = d.pop("maxInFlight")

print(f"totals since last RESET: {json.dumps(d)}")
hit = sorted(((al, v, conf[al]) for al, v in mx.items() if al in conf and v >= conf[al]), key=lambda t: -t[1])
print(f"airlines pinned at their limit ({len(hit)}):")
for al, v, lim in hit:
    print(f"  {al}: maxInFlight={v} >= limit={lim}")
near = sorted(((al, v, conf[al]) for al, v in mx.items() if al in conf and 0 < v < conf[al]),
              key=lambda t: -t[1] / t[2])[:5]
print("closest below limit:", ", ".join(f"{al} {v}/{lim}" for al, v, lim in near))
