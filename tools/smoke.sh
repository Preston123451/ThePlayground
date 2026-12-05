#!/usr/bin/env bash
# Runs the whole-story smoke test on Fabric's headless game-test server (uses the build lock).
cd "$(dirname "$0")/.."
exec 9>.build.lock
flock 9
timeout 1200 ./gradlew runGametest --offline -q > build/smoke.log 2>&1
code=$?
grep -E "SMOKE|Exception|ERROR|Caused by|passed|failed" build/smoke.log | grep -v "SMOKE begin .* ok" | head -${LINES_OUT:-60}
echo "exit: $code"
