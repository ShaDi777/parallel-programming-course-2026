#!/usr/bin/env bash
# Замеры для отчёта ЛР 4, результаты в data/:
#   scale.csv        время уровней 0 (только запуск), 1 и 2 от числа партиций, 3 запуска на точку
#   map-workers.csv  время уровня 1 от числа map-воркеров (4 партиции), 3 запуска на точку
#   phases.csv       время этапов для точек уровней 1 и 2 (scripts/time-phases.py)
#   shuffle.csv      записи в shuffle и DLQ на уровнях 1-4, сырой вывод стенда в level-N.log
# Графики по этим данным строит scripts/make-plots.py.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
JAVA="$(cd "$HERE/../student-java" && pwd)"
DATA="$HERE/data"
PARTITIONS=(1 2 4 8 16)
MAP_WORKERS=(1 2 4 8 16)
MAP_WORKERS_IN_SERIES=4
RUNS=3
TIMEFORMAT='%R'
export LC_ALL=C PYTHONUTF8=1

mkdir -p "$DATA"
cd "$JAVA"
[ -f out/Main.class ] || ./build.sh

# Вывод стенда — в data/last-run.log, внешнее время прогона — в data/last-time.log
run_stand() { # $1=уровень  $2=партиции  $3=map-воркеры
  { time ./run.sh --level "$1" --partitions "$2" --map-workers "$3" > "$DATA/last-run.log" 2>&1; } 2> "$DATA/last-time.log"
}

ms() { awk '{printf "%.0f", $1 * 1000}' "$DATA/last-time.log"; }
# число из строки статистики стенда после «ключ»; у уровня 0 статистики нет — пусто
metric() { { grep -o "$1[0-9]*" "$DATA/last-run.log" | head -n 1 | tr -dc '0-9'; } || true; }
# «по партициям=[8413, 4138]» -> «8413 4138»
per_partition() { { sed -n 's/.*по партициям=\[\(.*\)\].*/\1/p' "$DATA/last-run.log" | head -n 1 | tr -d ',\r'; } || true; }

# 1. время от числа партиций
scale="$DATA/scale.csv"
echo "level,partitions,run,ms,shuffle,per_partition" > "$scale"
for level in 0 1 2; do
  for p in "${PARTITIONS[@]}"; do
    for ((run = 1; run <= RUNS; run++)); do
      run_stand "$level" "$p" "$MAP_WORKERS_IN_SERIES"
      echo "$level,$p,$run,$(ms),$(metric 'shuffle='),$(per_partition)" >> "$scale"
    done
  done
done

# 2. время от числа map-воркеров
workers="$DATA/map-workers.csv"
echo "map_workers,run,ms" > "$workers"
for m in "${MAP_WORKERS[@]}"; do
  for ((run = 1; run <= RUNS; run++)); do
    run_stand 1 4 "$m"
    echo "$m,$run,$(ms)" >> "$workers"
  done
done

# 3. время этапов: вместо ./run.sh тот же harness.py в обёртке scripts/time-phases.py
phases="$DATA/phases.csv"
echo "level,partitions,run,wall_ms,connect_ms,map_ms,reduce_ms,exit_ms,broker_busy_ms" > "$phases"
for level in 1 2; do
  for p in "${PARTITIONS[@]}"; do
    for ((run = 1; run <= RUNS; run++)); do
      { time python3 "$HERE/scripts/time-phases.py" --level "$level" --partitions "$p" \
          --map-workers "$MAP_WORKERS_IN_SERIES" --cmd java -cp "$JAVA/out" Main > "$DATA/last-run.log" 2>&1; } 2> "$DATA/last-time.log"
      line="$(grep '^PHASES,' "$DATA/last-run.log" | tr -d '\r')"
      echo "$level,$p,$run,$(ms),${line#PHASES,}" >> "$phases"
    done
  done
done

# 4. записи в shuffle и DLQ по уровням
shuffle="$DATA/shuffle.csv"
echo "level,shuffle,dlq,dlq_unique,redeliveries" > "$shuffle"
for level in 1 2 3 4; do
  run_stand "$level" 4 4
  tr -d '\r' < "$DATA/last-run.log" > "$DATA/level-$level.log"
  echo "$level,$(metric 'shuffle='),$(metric 'DLQ='),$(metric 'уникальных '),$(metric 'повторных выдач=')" >> "$shuffle"
done

rm "$DATA/last-run.log" "$DATA/last-time.log"
echo "Готово: $DATA. Графики: python3 $HERE/scripts/make-plots.py"
