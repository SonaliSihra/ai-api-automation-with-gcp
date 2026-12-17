#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "${SCRIPT_DIR}/framework"

TEST_SUITE="${TEST_SUITE:-testxml}"
THREAD_COUNT="${DthreadCount:-1}"
GROUPS="${Dgroups:-ai}"

echo "Running suite=${TEST_SUITE} groups=${GROUPS} threads=${THREAD_COUNT}"
mvn test -DtestSuite="${TEST_SUITE}" -Dgroups="${GROUPS}" -DthreadCount="${THREAD_COUNT}"

# Optional: upload reports to GCS if GCS_BUCKET is configured
if [ -n "${GCS_BUCKET:-}" ] && command -v gsutil >/dev/null 2>&1; then
    test_timestamp=$(date '+%Y%m%d%H%M%S')
    [ -d target/surefire-reports ] && gsutil -m cp -r target/surefire-reports "gs://${GCS_BUCKET}/ai-api-automation/${TEST_SUITE}/${test_timestamp}/"
    [ -d Reports/Extent-Reports ] && gsutil -m cp -r Reports/Extent-Reports "gs://${GCS_BUCKET}/ai-api-automation/${TEST_SUITE}/${test_timestamp}/"
fi
