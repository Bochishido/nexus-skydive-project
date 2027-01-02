#!/usr/bin/env python3
"""Select CodeQL languages from the exact files changed by a GitHub event.

No third-party packages are required. Unknown/manual events fail safe to a full scan.
"""
from __future__ import annotations

import argparse
import os
import subprocess
import sys
from collections.abc import Iterable

ZERO_SHA_PREFIX = "0000000000000000000000000000000000000000"
JS_SUFFIXES = (".js", ".jsx", ".mjs", ".cjs", ".ts", ".tsx")
JVM_SUFFIXES = (".java", ".kt", ".gradle", ".gradle.kts", ".kts")


def classify_paths(paths: Iterable[str]) -> dict[str, bool]:
    """Return true for the CodeQL source families touched by these paths."""
    actions = False
    javascript = False
    java_kotlin = False

    for raw_path in paths:
        path = raw_path.replace("\\", "/")[2:] if raw_path.replace("\\\\", "/").startswith("./") else raw_path.replace("\\\\", "/")
        if not path:
            continue

        if (
            path.startswith(".github/workflows/")
            or path.startswith(".github/actions/")
            or path.endswith("/action.yml")
            or path.endswith("/action.yaml")
            or path in {"action.yml", "action.yaml"}
        ):
            actions = True

        if (
            path.startswith(("core/", "skydive/"))
            or path in {"package.json", "package-lock.json"}
            or path.endswith(JS_SUFFIXES)
        ):
            javascript = True

        if (
            path.startswith(("android/", "gradle/"))
            or path.endswith(JVM_SUFFIXES)
            or path in {"build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts"}
        ):
            java_kotlin = True

    return {
        "actions": actions,
        "javascript_typescript": javascript,
        "java_kotlin": java_kotlin,
    }


def self_test() -> None:
    cases = [
        (
            [".github/workflows/security-analysis.yml"],
            {"actions": True, "javascript_typescript": False, "java_kotlin": False},
        ),
        (
            ["android/app/src/main/java/example/App.kt"],
            {"actions": False, "javascript_typescript": False, "java_kotlin": True},
        ),
        (
            ["core/src/index.mjs", "skydive/src/router.js"],
            {"actions": False, "javascript_typescript": True, "java_kotlin": False},
        ),
        (
            ["scripts/ci/check-markdown-links.mjs"],
            {"actions": False, "javascript_typescript": True, "java_kotlin": False},
        ),
        (
            ["docs/PROJECT_COMMAND_CENTER.md", "README.md"],
            {"actions": False, "javascript_typescript": False, "java_kotlin": False},
        ),
        (
            [".github/ISSUE_TEMPLATE/bug_report.yml"],
            {"actions": False, "javascript_typescript": False, "java_kotlin": False},
        ),
        (
            ["android/build.gradle.kts", "core/package.json"],
            {"actions": False, "javascript_typescript": True, "java_kotlin": True},
        ),
    ]
    for paths, expected in cases:
        actual = classify_paths(paths)
        if actual != expected:
            raise AssertionError(f"classification mismatch for {paths}: {actual} != {expected}")
    print(f"CodeQL scope self-test passed ({len(cases)} cases).")


def changed_paths(event: str, base: str, head: str) -> list[str] | None:
    """Return None for a deliberate full scan, otherwise exact changed paths."""
    if event in {"schedule", "workflow_dispatch"}:
        return None
    if event == "push" and (not base or base.startswith(ZERO_SHA_PREFIX)):
        return None
    if event not in {"pull_request", "push"}:
        return None
    if not base or not head:
        raise ValueError("A pull-request/push scan requires exact base and head SHAs.")

    result = subprocess.run(
        ["git", "diff", "--name-only", f"{base}...{head}"],
        check=True,
        capture_output=True,
        text=True,
    )
    return [line for line in result.stdout.splitlines() if line.strip()]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--event", default=os.environ.get("GITHUB_EVENT_NAME", ""))
    parser.add_argument("--base", default=os.environ.get("BASE_SHA", ""))
    parser.add_argument("--head", default=os.environ.get("HEAD_SHA", ""))
    parser.add_argument("--github-output", default=os.environ.get("GITHUB_OUTPUT", ""))
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()

    try:
        if args.self_test:
            self_test()
            return 0

        paths = changed_paths(args.event, args.base, args.head)
        full_scan = paths is None
        scope = (
            {
                "actions": True,
                "javascript_typescript": True,
                "java_kotlin": True,
            }
            if full_scan
            else classify_paths(paths)
        )

        if args.github_output:
            with open(args.github_output, "a", encoding="utf-8") as output:
                for language, selected in scope.items():
                    output.write(f"{language}={'true' if selected else 'false'}\n")

        print("CodeQL scope: " + ", ".join(
            f"{language}={'all' if full_scan else ('run' if selected else 'skip')}"
            for language, selected in scope.items()
        ))
        if paths is not None:
            print(f"Changed paths inspected: {len(paths)}")
        return 0
    except (OSError, subprocess.CalledProcessError, ValueError, AssertionError) as exc:
        print(f"CodeQL scope detection failed: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
