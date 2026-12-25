#!/bin/bash
# Prints the results of the tests as Markdown, and writes the coverage to a file for the badge of the README.
# Usage: tools/coverage.sh <badge.json>, after ./gradlew koverVerifyDebug
set -euo pipefail

coverage=$(./gradlew -q koverLogDebug | grep -oE '[0-9]+(\.[0-9])?' | head -1)
tests=$(cat app/build/test-results/testDebugUnitTest/*.xml | grep -c '<testcase ')

echo "{\"schemaVersion\":1,\"label\":\"coverage\",\"message\":\"$coverage%\",\"color\":\"brightgreen\"}" > "$1"
echo "| Tests | Lines covered, without the views |"
echo "| --- | --- |"
echo "| $tests | $coverage% |"
