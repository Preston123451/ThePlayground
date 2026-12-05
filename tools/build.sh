#!/usr/bin/env bash
# Serialised build: several people/agents may call this at once; only one Gradle runs at a time.
# Usage: tools/build.sh [gradle tasks...]   (default: compileJava)
cd "$(dirname "$0")/.."
exec 9>.build.lock
flock 9
tasks="${*:-compileJava}"
./gradlew $tasks --offline -q 2>&1 | grep -E "error|warning: \[removal|FAIL|BUILD|Exception" | head -80
echo "exit: ${PIPESTATUS[0]}"
