#!/usr/bin/env python3
"""Convert AndroidJUnitRunner instrumentation status output into JUnit XML."""
from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

source = Path(sys.argv[1])
destination = Path(sys.argv[2])
status: dict[str, str] = {}
cases: list[tuple[str, str, int, str, str]] = []

for raw_line in source.read_text(errors="replace").splitlines():
    line = raw_line.strip()
    if line.startswith("INSTRUMENTATION_STATUS: "):
        key_value = line.removeprefix("INSTRUMENTATION_STATUS: ")
        key, separator, value = key_value.partition("=")
        if separator:
            status[key] = value
    elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
        try:
            code = int(line.rsplit(":", 1)[1].strip())
        except ValueError:
            status = {}
            continue
        if code in (0, -2, -3) and status.get("test"):
            cases.append((
                status.get("class", "unknown"),
                status["test"],
                code,
                status.get("stack", ""),
                status.get("stream", ""),
            ))
            status = {}
        elif code not in (1,):
            status = {}

suite = ET.Element("testsuite", {
    "name": "AndroidJUnitRunner",
    "tests": str(len(cases)),
    "failures": str(sum(1 for case in cases if case[2] == -2)),
    "errors": "0",
    "skipped": str(sum(1 for case in cases if case[2] == -3)),
})
for class_name, test_name, code, stack, stream in cases:
    case = ET.SubElement(suite, "testcase", {
        "classname": class_name,
        "name": test_name,
    })
    if code == -2:
        failure = ET.SubElement(case, "failure", {
            "message": "Android instrumentation test failed",
            "type": "AssertionError",
        })
        failure.text = stack or stream or "Failure details were not provided by AndroidJUnitRunner."
    elif code == -3:
        ET.SubElement(case, "skipped", {"message": "Skipped by AndroidJUnitRunner"})

if not cases:
    suite.set("errors", "1")
    error = ET.SubElement(suite, "error", {"message": "No completed instrumentation test cases were reported"})
    error.text = source.read_text(errors="replace")[-8000:]

ET.indent(suite, space="  ")
destination.parent.mkdir(parents=True, exist_ok=True)
ET.ElementTree(suite).write(destination, encoding="utf-8", xml_declaration=True)
print(
    f"JUNIT_XML={destination} tests={suite.get('tests')} "
    f"failures={suite.get('failures')} errors={suite.get('errors')} skipped={suite.get('skipped')}"
)
