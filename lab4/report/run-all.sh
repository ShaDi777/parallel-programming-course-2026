#!/usr/bin/env bash
# Демонстрация ЛР 4: собрать воркера и прогнать стенд на всех четырёх уровнях.
#   ./run-all.sh                                # по умолчанию 4 map-воркера и 4 партиции
#   ./run-all.sh --partitions 8 --map-workers 8
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
cd "$HERE/../student-java"
./build.sh
./run.sh "$@"
