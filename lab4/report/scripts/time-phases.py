#!/usr/bin/env python3
"""Время этапов одного прогона стенда: обёртка над kit-овским harness.py, сам стенд не меняется.

Помимо обычного вывода печатает строку (миллисекунды):
    PHASES,<до первого запроса>,<до последнего ACK>,<до последнего RESULT>,<до выхода>,<брокер занят>
Аргументы — те же, что у harness.py.
"""
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
import harness

first_request = None
last_ok = {}
busy = 0.0
dispatch = harness.Broker.dispatch


def timed_dispatch(self, client, line):
    global first_request, busy
    begin = time.perf_counter()
    reply = dispatch(self, client, line)
    busy += time.perf_counter() - begin
    if first_request is None:
        first_request = begin
    if reply == "OK":
        last_ok[line.split(" ", 1)[0]] = time.perf_counter()
    return reply


def timed_run(args, level):
    started = time.perf_counter()
    error = harness_run(args, level)
    finished = time.perf_counter()
    connected = first_request or started
    acked = last_ok.get("ACK", connected)
    reduced = last_ok.get("RESULT", acked)
    stages = (connected - started, acked - connected, reduced - acked, finished - reduced, busy)
    print("PHASES," + ",".join(f"{seconds * 1000:.0f}" for seconds in stages), flush=True)
    return error


harness.Broker.dispatch = timed_dispatch
harness_run = harness.run
harness.run = timed_run
sys.exit(harness.main())
