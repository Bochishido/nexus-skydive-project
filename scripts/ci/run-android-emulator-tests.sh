#!/usr/bin/env bash
set -Eeuo pipefail

workspace="$1"
require_report="$2"
if [[ -z "$workspace" || ! -d "$workspace" ]]; then
  echo "Invalid explicit workspace: '$workspace'"
  exit 2
fi
workspace="$(cd "$workspace" && pwd -P)"
bundle_dir="$workspace/android-emulator-bundle"
evidence_dir="$workspace/android/app/build/outputs/pec-emulator-evidence"
mkdir -p "$evidence_dir/screenshots"
exec > >(tee "$evidence_dir/runner-output.log") 2>&1

app_package="com.bochishido.nexus.skydive.m14test"
test_package="$app_package.test"
test_exit=1

sanitize_log() {
  local source_file="$1"
  local destination_file="$2"
  sed -E \
    -e 's/(Authorization[=: ]+)([A-Za-z][A-Za-z0-9_-]*[[:space:]]+)?[^[:space:],;]+/\1[REDACTED]/Ig' \
    -e 's/((Bearer|access[_-]?token|refresh[_-]?token|api[_-]?key|password)[=: ]+)[^[:space:],;]+/\1[REDACTED]/Ig' \
    -e 's/(gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,})/[REDACTED]/Ig' \
    "$source_file" > "$destination_file"
}

verify_log_sanitizer() {
  local fixture="$evidence_dir/sanitizer-fixture.log"
  local sanitized="$evidence_dir/sanitizer-fixture-redacted.log"
  printf '%s\n' \
    'Authorization: Bearer fixture-token-value' \
    'Bearer standalone-fixture-value' \
    'access_token=fixture-access-value' \
    'ghp_aaaaaaaaaaaaaaaaaaaaaaaaaaaa' \
    'github_pat_bbbbbbbbbbbbbbbbbbbbbbbbbbbb' > "$fixture"
  sanitize_log "$fixture" "$sanitized"
  if grep -Eq 'fixture-token-value|standalone-fixture-value|fixture-access-value|ghp_|github_pat_' "$sanitized"; then
    echo "Log sanitizer regression check failed; sensitive fixture material remained."
    return 1
  fi
  rm -f "$fixture" "$sanitized"
  echo "LOG_SANITIZER_REGRESSION=PASS"
}

collect_evidence() {
  local shell_exit=$?
  set +e
  echo "Evidence collection: shell_exit=$shell_exit test_exit=$test_exit"
  timeout 20s adb wait-for-device >/dev/null 2>&1
  timeout 15s adb logcat -d -b crash -v threadtime > "$evidence_dir/crash-logcat-raw.txt" 2>/dev/null
  if [[ -s "$evidence_dir/crash-logcat-raw.txt" ]]; then
    sanitize_log "$evidence_dir/crash-logcat-raw.txt" "$evidence_dir/crash-logcat.txt"
    rm -f "$evidence_dir/crash-logcat-raw.txt"
  fi
  app_pid="$(timeout 10s adb shell pidof -s "$app_package" 2>/dev/null | tr -d '\r')"
  if [[ -n "$app_pid" ]]; then
    timeout 15s adb logcat -d -b all --pid="$app_pid" -v threadtime > "$evidence_dir/app-logcat-raw.txt" 2>/dev/null
  else
    timeout 15s adb logcat -d -b all -v threadtime | grep -F "$app_package" > "$evidence_dir/app-logcat-raw.txt" 2>/dev/null
  fi
  if [[ -s "$evidence_dir/app-logcat-raw.txt" ]]; then
    sanitize_log "$evidence_dir/app-logcat-raw.txt" "$evidence_dir/app-logcat.txt"
    rm -f "$evidence_dir/app-logcat-raw.txt"
  fi
  timeout 15s adb shell screencap -p /sdcard/pec-emulator-final.png >/dev/null 2>&1
  timeout 20s adb pull /sdcard/pec-emulator-final.png "$evidence_dir/final-screen.png" >/dev/null 2>&1
  timeout 20s adb pull "/sdcard/Android/data/$app_package/files/pec-m1-5" "$evidence_dir/screenshots/" >/dev/null 2>&1
  echo "EMULATOR_TEST_EXIT=$test_exit"
  echo "SCRIPT_EXIT=$shell_exit"
  return 0
}
trap collect_evidence EXIT

verify_log_sanitizer
echo "Resolved explicit workspace: $workspace"
echo "Action working directory: $PWD"
test -d "$bundle_dir"
find "$bundle_dir" -maxdepth 1 -type f -printf '%f %s bytes\n'
app_apk="$bundle_dir/skydive-emulator-app.apk"
test_apk="$bundle_dir/skydive-emulator-tests.apk"
test -s "$app_apk"
test -s "$test_apk"
(cd "$bundle_dir" && sha256sum -c SHA256SUMS.txt)
adb install -r "$app_apk"
adb install -r "$test_apk"
adb shell pm path "$app_package"
adb shell pm path "$test_package"
adb shell am force-stop "$app_package"

set +e
adb shell am instrument -w -r "$test_package/androidx.test.runner.AndroidJUnitRunner" > "$evidence_dir/instrumentation-output.txt" 2>&1
test_exit=$?
set -e
cat "$evidence_dir/instrumentation-output.txt"
python3 "$workspace/scripts/ci/instrumentation-to-junit.py" \
  "$evidence_dir/instrumentation-output.txt" "$evidence_dir/instrumentation-results.xml"
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|INSTRUMENTATION_STATUS_CODE: -[23]' "$evidence_dir/instrumentation-output.txt"; then
  test_exit=1
fi
if ! grep -Eq 'OK \([1-9][0-9]* tests?\)' "$evidence_dir/instrumentation-output.txt"; then
  echo "Instrumentation did not report at least one successful test."
  test_exit=1
fi

if [[ "$require_report" == "1" ]]; then
  report_path="files/diagnostics/latest-device-self-test.json"
  if adb shell run-as "$app_package" test -s "$report_path"; then
    adb shell run-as "$app_package" cat "$report_path" > "$evidence_dir/persisted-device-self-test.json"
    python3 - "$evidence_dir/persisted-device-self-test.json" <<'PY'
import hashlib
import json
import os
import pathlib
import re
import sys

path = pathlib.Path(sys.argv[1])
raw = path.read_bytes()
if not raw or len(raw) > 32 * 1024:
    raise SystemExit("Persisted self-test report is empty or exceeds 32 KiB")
report = json.loads(raw)
if set(report) != {"payload", "payloadSha256"}:
    raise SystemExit("Unexpected top-level report fields")
if not re.fullmatch(r"[0-9a-f]{64}", report["payloadSha256"]):
    raise SystemExit("Malformed report payload SHA-256")
payload = report["payload"]
raw_text = raw.decode("utf-8")
payload_key = raw_text.find('"payload"')
if payload_key < 0:
    raise SystemExit("Persisted report has no raw payload field")
payload_start = raw_text.find(":", payload_key) + 1
while payload_start < len(raw_text) and raw_text[payload_start].isspace():
    payload_start += 1
_, payload_end = json.JSONDecoder().raw_decode(raw_text, payload_start)
raw_payload = raw_text[payload_start:payload_end].encode("utf-8")
actual_digest = hashlib.sha256(raw_payload).hexdigest()
if actual_digest != report["payloadSha256"]:
    raise SystemExit("Persisted report payload SHA-256 does not match its exact serialized bytes")
expected_payload = {
    "schemaVersion", "source", "reportId", "createdAtEpochMs",
    "app", "device", "capabilities", "checks", "limitations",
}
if set(payload) != expected_payload:
    raise SystemExit("Unexpected diagnostic payload fields")
if payload["schemaVersion"] != "nexus-device-self-test/v1":
    raise SystemExit("Unexpected diagnostic report schema")
app_info = payload["app"]
if app_info["packageName"] != "com.bochishido.nexus.skydive.m14test":
    raise SystemExit("Persisted report package identity does not match the tested app")
if app_info["versionName"] != "0.1.0-alpha.33" or app_info["versionCode"] != 33:
    raise SystemExit("Persisted report version identity does not match the tested app")
expected_commit = os.environ.get("NEXUS_SOURCE_COMMIT") or os.environ.get("GITHUB_SHA", "")
if re.fullmatch(r"[0-9a-fA-F]{40}", expected_commit) and app_info["sourceCommit"] != expected_commit:
    raise SystemExit("Persisted report source SHA does not match this workflow run")
expected_branch = os.environ.get("GITHUB_HEAD_REF") or os.environ.get("GITHUB_REF_NAME", "")
if expected_branch and app_info["sourceBranch"] != expected_branch:
    raise SystemExit("Persisted report source branch does not match this workflow run")
expected_nested = {
    "app": {"versionName", "versionCode", "packageName", "sourceCommit", "sourceBranch", "buildType", "supportedAbis"},
    "device": {"manufacturer", "model", "androidApiLevel", "totalMemoryBytes", "availableMemoryBytes", "availableStorageBytes", "thermalStatus"},
    "capabilities": {
        "androidKeystoreAvailable", "coreConfigured", "coreConnectionReady",
        "localModelImported", "localModelIntegrityVerified", "localModelEngineReady",
        "cameraPermissionGranted", "microphonePermissionGranted",
        "accessibilityEnabled", "accessibilityServiceConnected",
        "offlineAsrPackInstalled", "offlineVoicePackInstalled",
    },
}
for key, allowed in expected_nested.items():
    if set(payload[key]) != allowed:
        raise SystemExit(f"Unexpected {key} fields")
if len(payload["checks"]) > 32 or len(payload["limitations"]) > 12:
    raise SystemExit("Diagnostic report list limit exceeded")
for check in payload["checks"]:
    if set(check) not in (
        {"testId", "status", "summary", "durationMs"},
        {"testId", "status", "summary", "durationMs", "failureCode"},
    ):
        raise SystemExit("Unexpected diagnostic check fields")
    if len(check["summary"]) > 240:
        raise SystemExit("Diagnostic summary exceeds its bound")
for limitation in payload["limitations"]:
    if not isinstance(limitation, str) or len(limitation) > 180:
        raise SystemExit("Invalid diagnostic limitation")
print(f"REPORT_SCHEMA={payload['schemaVersion']}")
print(f"REPORT_BYTES={len(raw)}")
print(f"REPORT_PAYLOAD_SHA256={report['payloadSha256']}")
print("REPORT_DIGEST_VERIFICATION=PASS")
print("REPORT_FIELD_ALLOWLIST=PASS")
print("REPORT_PRIVACY_FIELD_VALIDATION=PASS")
PY
  else
    echo "Persisted device self-test report was not found in app-private storage."
    test_exit=1
  fi
fi

exit "$test_exit"
