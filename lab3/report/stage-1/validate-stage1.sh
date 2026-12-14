#!/usr/bin/env bash
# Validates stage-1 correctness for one or more implementations.
#
# Runs the query search on ALL 20 queries for each impl and feeds the output to
# student-java/check.sh, which compares counts and top-10 against
# ../data/expected-stage1.txt (the ms= field is ignored).
#
#   ./validate-stage1.sh                # seq, pool, forkjoin
#   ./validate-stage1.sh pool forkjoin  # chosen implementations
#
# Raw outputs are kept in data/validate-<impl>.txt for inspection.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
JAVA_PROJECT="$(cd "$HERE/../../student-java" && pwd)"
CP="$JAVA_PROJECT/out"
P="$(sysctl -n hw.logicalcpu 2>/dev/null || nproc)"

if [ "$#" -eq 0 ]; then
  IMPLS=(seq pool forkjoin)
else
  IMPLS=("$@")
fi
PASS=0
FAIL=0

export LC_ALL=C
mkdir -p "$HERE/data"
cd "$JAVA_PROJECT"    # check.sh and Stage1Main resolve ../data relative to CWD

if [ ! -f "$CP/lab3/stage1/Stage1Main.class" ]; then
  echo "Stage1Main not built yet; running ./build.sh"
  ./build.sh
fi

echo "P = $P; validating: ${IMPLS[*]}"
echo
for impl in "${IMPLS[@]}"; do
  out="$HERE/data/validate-$impl.txt"
  echo "== $impl =="
  java -Xmx2g -cp "$CP" lab3.stage1.Stage1Main \
    --impl "$impl" --threads "$P" --queries all > "$out" 2>&1
  result="$(./check.sh "$out")"
  echo "   $result"
  if [[ "$result" == *"queries match"* ]]; then
    PASS=$((PASS + 1))
  else
    FAIL=$((FAIL + 1))
  fi
  echo
done

echo "validated: PASS=$PASS FAIL=$FAIL (impls: ${IMPLS[*]})"
exit "$FAIL"