#!/usr/bin/env bash
set -Eeuo pipefail

if [[ "$#" -lt 1 ]]; then
  echo "Usage: gradle-with-plugin-resolution-retry.sh <command> [arguments...]" >&2
  exit 2
fi

command=("$@")
log_file="$(mktemp "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/nexus-gradle-plugin-resolution.XXXXXX")"
cleanup() {
  rm -f "$log_file"
}
trap cleanup EXIT

# A previous run showed a transient Gradle Plugin Portal resolution failure for
# this exact marker before any task was configured. Retry only that pre-build
# failure once, asking Gradle to refresh dependency metadata. All source, compile,
# lint, test and packaging failures remain fail-fast.
for attempt in 1 2; do
  echo "Gradle invocation attempt $attempt/2: ${command[*]}"
  set +e
  "${command[@]}" 2>&1 | tee "$log_file"
  command_status=${PIPESTATUS[0]}
  set -e

  if [[ "$command_status" -eq 0 ]]; then
    exit 0
  fi

  if [[ "$attempt" -eq 1 ]] &&
     grep -Fq "Plugin [id: 'org.jetbrains.kotlin.plugin.compose', version: '2.3.0'" "$log_file"; then
    echo "Detected the known Compose plugin marker resolution failure before build configuration."
    echo "Retrying once with --refresh-dependencies; no tasks were executed on the failed attempt."
    command+=(--refresh-dependencies)
    sleep 8
    continue
  fi

  exit "$command_status"
done

exit 1
