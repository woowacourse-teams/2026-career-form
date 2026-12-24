#!/usr/bin/env bash
# CF-600 증거 사진(저장소에 넣지 않는 임시 도구). replay.sh와 같은 방법으로 서버를 켜고 photo.mjs를 돌린다.
# 사용: photo.sh <worktree> <사진 폴더>
set -uo pipefail
SELF=$(realpath "$0")
. "$(dirname "$SELF")/../../bin/env.sh"
[ -n "${CF_LOCKED:-}" ] || exec "$RUN/bin/heavy.sh" bash "$SELF" "$@"
[ "$CF_LOCKED" = heavy ] || { echo "heavy 잠금 안에서만 돈다" >&2; exit 90; }
TREE=$(realpath "$1"); OUT=$(realpath -m "$2")
MONGO_PORT=27117
REC=$(mktemp -d "$RUN/logs/photo-XXXXXX")
PIDS=()
cleanup() {
  for p in "${PIDS[@]}"; do kill "$p" 2>/dev/null; done
  for p in "${PIDS[@]}"; do wait "$p" 2>/dev/null; done
  rm -rf "$REC/db"
}
trap cleanup EXIT
for port in 8080 "$MONGO_PORT"; do
  if (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then echo "포트 $port 를 다른 프로그램이 쓰고 있다" >&2; exit 3; fi
done
KEY=$(git -C "$TREE" rev-parse HEAD:backend)
git -C "$TREE" diff --quiet HEAD -- backend || { echo "backend에 커밋하지 않은 변경이 있다" >&2; exit 4; }
JAR="$RUN/jars/$KEY.jar"
[ -f "$JAR" ] || { echo "jar가 없다: replay.sh를 먼저 돌린다" >&2; exit 4; }
(cd "$TREE/frontend" && VITE_API_BASE_URL=http://localhost:8080 npx wxt build) >"$REC/wxt.log" 2>&1 </dev/null || { tail -40 "$REC/wxt.log" >&2; exit 5; }
echo "확장: $(basename "$TREE") ($(git -C "$TREE" rev-parse --short HEAD), 바뀐 파일 $(git -C "$TREE" status --porcelain | wc -l)개)"
mkdir "$REC/db"
mongod --dbpath "$REC/db" --port "$MONGO_PORT" --bind_ip 127.0.0.1 --wiredTigerCacheSizeGB 0.25 >"$REC/mongod.log" 2>&1 </dev/null &
PIDS+=($!)
SPRING_MONGODB_URI="mongodb://127.0.0.1:$MONGO_PORT/career-form" SPRING_PROFILES_ACTIVE=local java -Xmx768m -jar "$JAR" >"$REC/backend.log" 2>&1 </dev/null &
PIDS+=($!)
curl --fail --silent --show-error --output /dev/null --retry 90 --retry-delay 1 --retry-all-errors http://localhost:8080/actuator/health 2>"$REC/health.log" || { tail -40 "$REC/backend.log" >&2; exit 6; }
mkdir -p "$OUT"
cd "$TREE/frontend"
TREE="$TREE" node "$(dirname "$SELF")/photo.mjs" "$SNAP" "$OUT" </dev/null; CODE=$?
echo "사진 촬영 종료 코드: $CODE"
exit "$CODE"
