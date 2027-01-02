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
ensure_adb_ready() {
  local attempt devices serial boot_completed
  echo "=== Verify Android emulator ADB readiness ==="
  for attempt in $(seq 1 15); do
    timeout 5s adb start-server >/dev/null 2>&1 || true
    devices="$(timeout 10s adb devices -l 2>&1 || true)"
    printf '%s\n' "$devices"
    serial="$(awk '$1 ~ /^emulator-[0-9]+$/ && $2 == "device" { print $1; exit }' <<< "$devices")"
    if [[ -n "$serial" ]]; then
      boot_completed="$(timeout 10s adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
      if [[ "$boot_completed" == "1" ]]; then
        echo "ADB_DEVICE_READY=$serial"
        return 0
      fi
    fi
    sleep 2
  done
  echo "ADB_DEVICE_NOT_READY: Android emulator did not expose a booted ADB device after bounded retries."
  timeout 10s adb devices -l || true
  return 1
}
ensure_adb_ready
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

: > "$evidence_dir/instrumentation-output.txt"
test_exit=0

reset_app_private_data() {
  local scenario="$1"
  local result
  echo "=== Reset app-private state before $scenario (external CI shell) ==="
  if ! result="$(adb shell pm clear "$app_package" 2>&1 | tr -d '\r')"; then
    echo "App-data reset command failed before $scenario: $result"
    return 1
  fi
  if [[ "$result" != "Success" ]]; then
    echo "App-data reset did not report Success before $scenario: $result"
    return 1
  fi
  echo "APP_DATA_RESET=$scenario PASS"
}

preserve_app_screenshots() {
  local suite_name="$1"
  local expected_list="${2:-}"
  local source_dir="/sdcard/Android/data/$app_package/files/pec-m1-5"
  local destination="$evidence_dir/screenshots/$suite_name"
  local pull_ok=1
  local expected_count=0
  local -a expected_files=()

  mkdir -p "$destination"
  rm -f "$destination"/*.jpg

  if adb shell test -d "$source_dir"; then
    if ! adb pull "$source_dir/." "$destination/" >/dev/null 2>&1; then
      echo "SCREENSHOT_EVIDENCE[$suite_name]=COPY_FAILED"
      test_exit=1
      pull_ok=0
    fi
  elif [[ -n "$expected_list" ]]; then
    echo "SCREENSHOT_EVIDENCE[$suite_name]=SOURCE_DIRECTORY_MISSING"
    test_exit=1
    pull_ok=0
  fi

  if [[ -n "$expected_list" ]]; then
    IFS=',' read -r -a expected_files <<< "$expected_list"
    expected_count="${#expected_files[@]}"
    for filename in "${expected_files[@]}"; do
      if [[ ! -s "$destination/$filename" ]]; then
        echo "SCREENSHOT_EVIDENCE[$suite_name]=MISSING:$filename"
        test_exit=1
      fi
    done
  fi

  local captured_count
  captured_count="$(find "$destination" -maxdepth 1 -type f -name '*.jpg' | wc -l | tr -d ' ')"
  echo "SCREENSHOT_EVIDENCE[$suite_name]=$captured_count expected=$expected_count"

  # Clear only this app's test screenshot files after the copy has been checked.
  # Do not touch reports, task state, preferences or any other app data.
  if [[ "$pull_ok" -eq 1 ]] && adb shell "rm -f '$source_dir'/*.jpg" >/dev/null 2>&1; then
    echo "SCREENSHOT_SOURCE_CLEARED[$suite_name]=PASS"
  elif [[ "$pull_ok" -eq 1 ]]; then
    echo "SCREENSHOT_SOURCE_CLEARED[$suite_name]=FAIL"
    test_exit=1
  fi
}

run_instrumentation_suite() {
  local suite_name="$1"
  local class_name="$2"
  local expected_screenshots="${3:-}"
  local output_file="$evidence_dir/instrumentation-$suite_name-output.txt"
  local xml_file="$evidence_dir/instrumentation-$suite_name-results.xml"
  local command_exit=0

  echo "=== Android instrumentation suite: $suite_name ($class_name) ==="
  set +e
  if timeout --signal=TERM --kill-after=10s 300s \
    adb shell am instrument -w -r -e class "$class_name" \
      "$test_package/androidx.test.runner.AndroidJUnitRunner" > "$output_file" 2>&1; then
    command_exit=0
  else
    command_exit=$?
  fi
  set -e
  if [[ "$command_exit" -eq 124 || "$command_exit" -eq 137 ]]; then
    echo "INSTRUMENTATION_TIMEOUT[$suite_name]=300s"
  fi
  cat "$output_file" | tee -a "$evidence_dir/instrumentation-output.txt"
  python3 "$workspace/scripts/ci/instrumentation-to-junit.py" "$output_file" "$xml_file"

  if [[ "$command_exit" -ne 0 ]] ||
     grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|INSTRUMENTATION_STATUS_CODE: -[23]|Process crashed' "$output_file" ||
     ! grep -Eq 'OK \([1-9][0-9]* tests?\)' "$output_file"; then
    echo "Instrumentation suite failed: $suite_name (exit=$command_exit)"
    test_exit=1
  fi
  preserve_app_screenshots "$suite_name" "$expected_screenshots"
}

run_instrumentation_suite navigation "com.bochishido.nexus.skydive.SkydiveNavigationInstrumentedTest" "00-home.jpg,01-overview.jpg,02-tasks.jpg,03-activity.jpg,04-settings.jpg,20-new-local-task-section-below-fixed-header.jpg,21-local-task-records-above-navigation.jpg,05-device-self-test-report-preview.jpg,06-device-self-test-sharesheet.jpg,07-device-self-test.jpg,09-approvals.jpg"
run_instrumentation_suite memory-vault "com.bochishido.nexus.skydive.memory.MemoryVaultStoreInstrumentedTest"
run_instrumentation_suite accessibility-semantic-click "com.bochishido.nexus.skydive.accessibility.AccessibilityClickInstrumentedTest"
run_instrumentation_suite permission-denied "com.bochishido.nexus.skydive.PermissionDeniedInstrumentedTest" "15-microphone-permission-denied.jpg,16-camera-permission-denied.jpg,17-self-test-records-denied-permissions.jpg"
run_instrumentation_suite yuv-jpeg-encoding "com.bochishido.nexus.skydive.camera.Yuv420888JpegEncoderInstrumentedTest"

# CameraX-to-model handoff is user-triggered in the product. The host runner
# allows the instrumentation target to finish first, then revokes CAMERA from
# outside AndroidJUnitRunner and verifies the clean emulator is back in denied state.
# Revoking it inside instrumentation would kill the target process before test exit.
run_instrumentation_suite live-video-model-bridge "com.bochishido.nexus.skydive.camera.LiveVideoCameraInstrumentedTest"
adb shell am force-stop "$app_package"
adb shell pm revoke "$app_package" android.permission.CAMERA >/dev/null 2>&1 || true
# Android's package-manager shell command can return a non-zero shell
# status for the expected "denied" result on API 35. Preserve its output,
# then validate the exact state below; do not let set -e turn denial into a
# runner crash before we can report a meaningful PASS/FAIL.
# On Android 15, the permission check is exposed by the dumpsys package
# service, not by the `pm` shell command. AOSP prints PERMISSION_GRANTED (0)
# or PERMISSION_DENIED (-1); assert the exact denied result, not a guessed
# localized string or the shell exit status.
camera_permission_state="$(
  adb shell dumpsys package check-permission android.permission.CAMERA "$app_package" 2>&1 |
    tr -d '\r' || true
)"
case "$camera_permission_state" in
  -1)
    echo "CAMERA_PERMISSION_RESTORE_AFTER_BRIDGE=PASS"
    ;;
  0)
    echo "CAMERA_PERMISSION_RESTORE_AFTER_BRIDGE=FAIL: camera permission is still granted"
    test_exit=1
    ;;
  *)
    echo "CAMERA_PERMISSION_RESTORE_AFTER_BRIDGE=FAIL: unexpected permission check result: $camera_permission_state"
    test_exit=1
    ;;
esac

# Do not invoke pm clear from inside AndroidJUnitRunner: its process is hosted
# in the target app, so clearing that package kills the test process.
# Clear between completed suites from this external CI shell instead.
reset_app_private_data "emergency-stop"
run_instrumentation_suite emergency-stop "com.bochishido.nexus.skydive.EmergencyStopInstrumentedTest" "10-pending-approval-before-emergency-stop.jpg,11-emergency-stop-session-disarmed.jpg,11-emergency-stop-revoked-approval.jpg"

reset_app_private_data "process-recovery-prepare"
run_instrumentation_suite process-recovery-prepare "com.bochishido.nexus.skydive.ProcessRecoveryInstrumentedTest" "15-local-task-form-before-create.jpg,16-local-task-created-as-proposed.jpg,12-pending-approval-before-external-process-restart.jpg"

# AndroidJUnitRunner executes within the target app process. Terminate the app only
# after the prepare suite has returned, then relaunch it before the independent verifier.
adb shell am force-stop "$app_package"
adb shell monkey -p "$app_package" -c android.intent.category.LAUNCHER 1
app_restarted=0
for attempt in $(seq 1 30); do
  if adb shell pidof "$app_package" >/dev/null 2>&1; then
    app_restarted=1
    break
  fi
  sleep 1
done
if [[ "$app_restarted" -ne 1 ]]; then
  echo "App did not relaunch after the external process restart."
  test_exit=1
fi
run_instrumentation_suite process-recovery-verify "com.bochishido.nexus.skydive.ProcessRecoveryVerifyInstrumentedTest" "13-device-self-test-report-restored-after-process-restart.jpg,14-no-pending-approval-after-process-restart.jpg"
run_instrumentation_suite github-report-credentials "com.bochishido.nexus.skydive.diagnostics.GitHubReportCredentialStoreInstrumentedTest"

set +e
python3 - "$evidence_dir" <<'PY'
import copy
import pathlib
import sys
import xml.etree.ElementTree as ET

root_dir = pathlib.Path(sys.argv[1])
suite = ET.Element("testsuite", {
    "name": "NEXUS Skydive Android 15 instrumentation",
    "tests": "0",
    "failures": "0",
    "errors": "0",
    "skipped": "0",
})
expected_suites = {
    "navigation": 5,
    "memory-vault": 6,
    "accessibility-semantic-click": 1,
    "permission-denied": 1,
    "yuv-jpeg-encoding": 1,
    "live-video-model-bridge": 1,
    "emergency-stop": 1,
    "process-recovery-prepare": 1,
    "process-recovery-verify": 1,
    "github-report-credentials": 1,
}
for name, expected_tests in expected_suites.items():
    path = root_dir / f"instrumentation-{name}-results.xml"
    if not path.is_file():
        raise SystemExit(f"Missing Android instrumentation result: {name}")
    source = ET.parse(path).getroot()
    if int(source.get("tests", "0")) != expected_tests:
        raise SystemExit(
            f"{name}: expected {expected_tests} tests, got {source.get('tests', '0')}"
        )
    for field in ("tests", "failures", "errors", "skipped"):
        suite.set(field, str(int(suite.get(field, "0")) + int(source.get(field, "0"))))
    for case in list(source):
        suite.append(copy.deepcopy(case))

ET.indent(suite, space="  ")
ET.ElementTree(suite).write(
    root_dir / "instrumentation-results.xml",
    encoding="utf-8",
    xml_declaration=True,
)
print(
    "JUNIT_XML=instrumentation-results.xml "
    f"tests={suite.get('tests')} failures={suite.get('failures')} "
    f"errors={suite.get('errors')} skipped={suite.get('skipped')}"
)
expected_total = sum(expected_suites.values())
if int(suite.get("tests", "0")) != expected_total:
    raise SystemExit(
        f"Expected exactly {expected_total} Android instrumentation tests, got {suite.get('tests', '0')}"
    )
if any(int(suite.get(field, "0")) for field in ("failures", "errors", "skipped")):
    raise SystemExit("Android instrumentation failures, errors or skipped tests remain")
PY
merge_exit=$?
set -e
if [[ "$merge_exit" -ne 0 ]]; then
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
