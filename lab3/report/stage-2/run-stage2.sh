#!/usr/bin/env bash
# Stage-2 measurement runner: rate sweeps for the provided blocking and virtual-thread aggregators.
#
#   ./run-stage2.sh          # blocking pool=100, blocking pool=200, virtual-thread
#
# Each config runs a --sweep over RATES; the harness prints one row per rate with
# p99, late%, answered%, wrong, orphans, LIMIT and a trailing HOLDS/fails. Rows are
# parsed into data/<name>.csv. Requires the airline mock running (student-java/run-mock.sh).
#
# Rate lists are focused near each config's transition (holding -> first fails),
# with intermediate points; not much beyond the break, so no wasted far-off points.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
JAVA_PROJECT="$(cd "$HERE/../../student-java" && pwd)"

# per-config rate lists (searches/s): a few points below the transition, then the
# break and one point beyond it - no wasted far-off sub-threshold points.
RATES_POOL100="25,30,35,40,45"
RATES_POOL200="25,30,40,50,60,70,80,90"
RATES_VIRTUAL="25,50,100,200,300,320,340,360"
MEASURE_SECS=10
WARMUP=3
export LC_ALL=C

mkdir -p "$HERE/data" "$HERE/plots"
cd "$JAVA_PROJECT"

run_one() { # $1=name  $2=impl  $3=--opt args  $4=rates
  local name="$1" impl="$2" opts="$3" rates="$4"
  local raw="$HERE/data/$name.txt"
  echo "== $name (impl=$impl, opts='$opts') =="
  # shellcheck disable=SC2086
  ./run.sh --impl "$impl" --sweep "$rates" --seconds "$MEASURE_SECS" --warmup "$WARMUP" $opts > "$raw" 2>&1
  awk -v name="$name" \
      'BEGIN { print "name,rate,p50,p99,max,late,partial,answered,wrong,orphans,limit,req,threads,rss,holds" }
       NF>=15 && ($NF=="HOLDS" || $NF=="fails") {
         printf "%s,%d,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%d\n",
           name, $1, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14,
           ($NF=="HOLDS" ? 1 : 0)
       }' "$raw" > "$HERE/data/$name.csv"
  echo "  rows: $(wc -l < "$HERE/data/$name.csv")"
}

run_one blocking-pool100 lab3.stage2.BlockingAggregator   "--opt pool=100" "$RATES_POOL100"
run_one blocking-pool200 lab3.stage2.BlockingAggregator   "--opt pool=200" "$RATES_POOL200"
run_one virtual          lab3.stage2.VirtualThreadAggregator ""                "$RATES_VIRTUAL"

echo "ALL DONE"