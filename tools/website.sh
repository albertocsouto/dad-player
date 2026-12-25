#!/bin/bash
# Prepares the website in build/website: the page in site, the images of the README and Kover's report with the colors of the app.
# Prints the coverage as Markdown. Run it after ./gradlew koverVerifyDebug koverHtmlReportDebug
set -euo pipefail
cd "$(dirname "$0")/.."

website=build/website
report=$website/coverage
coverage=$(./gradlew -q koverLogDebug | grep -oE '[0-9]+(\.[0-9])?' | head -1)
tests=$(cat app/build/test-results/testDebugUnitTest/*.xml | grep -c '<testcase ')

rm -rf $website
mkdir -p $website
cp -R site/. $website
cp -R docs/images $website/images
cp -R app/build/reports/kover/htmlDebug $report

cat tools/coverage.css >> $report/css/coverage.css
cp docs/images/icon.svg $report/img/
find $report -name '*.html' -exec perl -pi -e 's|<head>|<head><meta name="viewport" content="width=device-width">|' {} +
echo "{\"schemaVersion\":1,\"label\":\"coverage\",\"message\":\"$coverage%\",\"color\":\"brightgreen\"}" > $report/coverage.json

echo "| Tests | Lines covered, without the views |"
echo "| --- | --- |"
echo "| $tests | $coverage% |"
