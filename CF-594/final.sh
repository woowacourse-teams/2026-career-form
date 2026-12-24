#!/usr/bin/env bash
# CF-594 마지막 검증: 대상 테스트, typecheck, lint, build, 전체 저장본 검사, 증거 사진.
T=$W/CF-594; RUN=$W/run-1224
L=$RUN/bin/light.sh; EV=$RUN/evidence/CF-594; SH=$RUN/shots/594
strip() { sed -E 's/\x1b\[[0-9;]*m//g'; }
set -o pipefail
cd $T/frontend
echo "HEAD $(git rev-parse HEAD) status=$(git status --porcelain | wc -l)"
echo "== unit v1-history"; $L npm run test:unit -- src/autofill/adapters/hplace/v1-history.test.ts --maxWorkers=2 2>&1 | strip > $EV/final-unit.txt; echo "unit EXIT=$?"; grep -E "Test Files|Tests " $EV/final-unit.txt
echo "== typecheck"; $L npm run typecheck 2>&1 | strip | tail -3; echo "typecheck EXIT=$?"
echo "== lint"; $L npm run lint 2>&1 | strip | tail -3; echo "lint EXIT=$?"
echo "== build"; $L npm run build 2>&1 | strip | tail -2; echo "build EXIT=$?"
echo "== replay"; rm -rf $SH/final; $RUN/bin/replay.sh $T $SH/final 2>&1 | tee $EV/final-replay.txt | tail -60; echo "replay EXIT=$?"
echo "== photo"; rm -rf $SH/photo; $EV/photo.sh $T $SH/photo 2>&1 | tail -30; echo "photo EXIT=$?"
for s in two-inputs no-input; do echo "== shape $s"; SHAPE=$s $EV/photo.sh $T $SH/photo 2>&1 | tail -30; echo "shape $s EXIT=$?"; done
