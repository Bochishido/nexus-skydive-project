#!/usr/bin/env python3
"""Create a user-reviewed training attestation for a v0.14 prepared dataset."""
import argparse, json, sys
from pathlib import Path

NATIVE_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(NATIVE_ROOT))
from nexus_lm_v019.approval import create_attestation


def main(argv=None):
    p = argparse.ArgumentParser(description="Create an explicit human review attestation. This does not legally clear data.")
    p.add_argument("--dataset", required=True)
    p.add_argument("--reviewer", required=True)
    p.add_argument("--rights-reviewed", action="store_true")
    p.add_argument("--quality-flags-reviewed", action="store_true")
    p.add_argument("--quarantine-reviewed", action="store_true")
    p.add_argument("--near-duplicates-reviewed", action="store_true")
    p.add_argument("--approve-training", action="store_true")
    a = p.parse_args(argv)
    result = create_attestation(a.dataset, reviewer=a.reviewer,
        rights_reviewed=a.rights_reviewed, quality_flags_reviewed=a.quality_flags_reviewed,
        quarantine_reviewed=a.quarantine_reviewed, near_duplicates_reviewed=a.near_duplicates_reviewed,
        approved_for_training=a.approve_training)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
