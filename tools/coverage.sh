#!/bin/bash
# Prepares Kover's report to publish it: the colors of the app, a layout for phones and the data for the badge of the README.
# Prints the results as Markdown. Run it after ./gradlew koverVerifyDebug koverHtmlReportDebug
set -euo pipefail
cd "$(dirname "$0")/.."

report=app/build/reports/kover/htmlDebug
coverage=$(./gradlew -q koverLogDebug | grep -oE '[0-9]+(\.[0-9])?' | head -1)
tests=$(cat app/build/test-results/testDebugUnitTest/*.xml | grep -c '<testcase ')

cat tools/coverage.css >> $report/css/coverage.css
cp docs/images/icon.svg $report/img/
find $report -name '*.html' -exec perl -pi -e 's|<head>|<head><meta name="viewport" content="width=device-width">|' {} +
echo "{\"schemaVersion\":1,\"label\":\"coverage\",\"message\":\"$coverage%\",\"color\":\"brightgreen\"}" > $report/coverage.json

echo "| Tests | Lines covered, without the views |"
echo "| --- | --- |"
echo "| $tests | $coverage% |"
