#!/usr/bin/env bash
# Stage 1 measurement runner for Lab 3 (Java implementation).
#
# Pipeline (config decisions are data-driven, not hardcoded):
#   1. Threshold sweep: for BOTH pool and forkjoin, measure query time vs
#      task-size on Q1/Q2/Q6/Q11 at P threads. -> data/threshold.csv
#   2. Pick the best task-size per version (minimum time on the heavy
#      queries Q1/Q2/Q6) via scripts/pick_best_task_size.py.
#   3. Speedup sweep: seq baseline, then each parallel version at its BEST
#      task-size, over threads {1,2,4,8,P,2P} on Q1/Q2/Q6/Q11. -> data/speedup.csv
#   4. Per-thread busy time for pool and forkjoin at their BEST task-size,
#      on Q1/Q2/Q6/Q11 at P threads. -> data/threadtime.csv
#
# Outputs land in ./data; consumed by scripts/make-plots.py.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
JAVA_PROJECT="$(cd "$HERE/../../student-java" && pwd)"
DATA_DIR="$(cd "$HERE/../../data" && pwd)"
CP="$JAVA_PROJECT/out"
VENV_PY="$(cd "$HERE/../../.venv" && pwd)/bin/python"

P="$(sysctl -n hw.logicalcpu 2>/dev/null || nproc)"
THREADS=(1 2 4 8 "$P" "$((P * 2))")
ALL_QUERIES="1,2,6,11"                 # heavy Q1,Q2,Q6 + light Q11
HEAVY="1,2,6"                          # used to pick the best task-size
TASK_SIZES=(1 2 4 8 16 32 64 256 1024 4096 16384 32768 65536 131072 262144 1000000)
JAVA_OPTS=(-Xmx2g -cp "$CP")

export LC_ALL=C
mkdir -p "$HERE/data" "$HERE/scripts" "$HERE/plots"
cd "$JAVA_PROJECT"    # Stage1Main resolves ../data relative to CWD

out="$HERE/data"
log="$out/run.log"
threshold_csv="$out/threshold.csv"
speedup_csv="$out/speedup.csv"
threadtime_csv="$out/threadtime.csv"

rm -f "$threshold_csv" "$speedup_csv" "$threadtime_csv"
exec > "$log" 2>&1

echo "P (logical CPUs) = $P"
echo "Threads: ${THREADS[*]}"
echo "Task sizes: ${TASK_SIZES[*]}"

# --- 1. threshold sweep: pool + forkjoin x all task-sizes x Q1,Q2,Q6,Q11 ----
for impl in pool forkjoin; do
  for ts in "${TASK_SIZES[@]}"; do
    echo "== $impl task-size=$ts threads=$P (queries $ALL_QUERIES) =="
    java "${JAVA_OPTS[@]}" lab3.stage1.Stage1Main \
      --impl "$impl" --threads "$P" --task-size "$ts" --queries "$ALL_QUERIES" \
      --csv "$threshold_csv"
  done
done

# --- 2. pick best task-size per version (min time on heavy queries) ---------
pool_ts=""
forkjoin_ts=""
i=0
while IFS= read -r val; do
  if [ "$i" -eq 0 ]; then
    pool_ts="$val"
  else
    forkjoin_ts="$val"
  fi
  i=$((i + 1))
done < <("$VENV_PY" "$HERE/scripts/pick_best_task_size.py" "$threshold_csv" "$HEAVY")
echo ">> best task-size: pool=$pool_ts forkjoin=$forkjoin_ts"

# --- 3. speedup sweep at each version's best task-size ----------------------
echo "== sequential baseline (queries $ALL_QUERIES) =="
java "${JAVA_OPTS[@]}" lab3.stage1.Stage1Main \
  --impl seq --threads 1 --queries "$ALL_QUERIES" --csv "$speedup_csv"

for cfg in "pool $pool_ts" "forkjoin $forkjoin_ts"; do
  set -- $cfg
  impl="$1"; ts="$2"
  for t in "${THREADS[@]}"; do
    echo "== $impl threads=$t task-size=$ts (queries $ALL_QUERIES) =="
    java "${JAVA_OPTS[@]}" lab3.stage1.Stage1Main \
      --impl "$impl" --threads "$t" --task-size "$ts" --queries "$ALL_QUERIES" \
      --csv "$speedup_csv"
  done
done

# --- 4. per-thread busy time at best task-size, on all four queries ---------
# 10 repeats; make-plots.py plots the distribution of the median run
for cfg in "pool $pool_ts" "forkjoin $forkjoin_ts"; do
  set -- $cfg
  impl="$1"; ts="$2"
  echo "== $impl thread-time threads=$P task-size=$ts (queries $ALL_QUERIES) x10 =="
  for r in 1 2 3 4 5 6 7 8 9 10; do
    java "${JAVA_OPTS[@]}" lab3.stage1.Stage1Main \
      --impl "$impl" --threads "$P" --task-size "$ts" --queries "$ALL_QUERIES" \
      --thread-time-csv "$threadtime_csv"
  done
done

echo "ALL DONE"