"""Create a provenance manifest for a local UTF-8 training corpus.

This records user declarations; it does not verify legal rights or licenses.
"""
from __future__ import annotations
import argparse
import hashlib
import json
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--data", required=True)
    parser.add_argument("--dataset-id", required=True)
    parser.add_argument("--title", required=True)
    parser.add_argument("--source-type", choices=["original", "public-domain", "licensed", "synthetic", "mixed"], required=True)
    parser.add_argument("--rights-status", choices=["owned", "public-domain", "licensed", "original-demo-text"], required=True)
    parser.add_argument("--license", required=True)
    parser.add_argument("--attribution", required=True)
    parser.add_argument("--allowed-use", choices=["pipeline-smoke-test", "model-training", "evaluation-only"], action="append", required=True)
    parser.add_argument("--source-uri", default="")
    args = parser.parse_args()
    path = Path(args.data)
    raw = path.read_bytes()
    raw.decode("utf-8")
    manifest = {
        "schema": "nexus-dataset-manifest-0.9",
        "dataset_id": args.dataset_id,
        "title": args.title,
        "source_type": args.source_type,
        "rights_status": args.rights_status,
        "license": args.license,
        "allowed_uses": sorted(set(args.allowed_use)),
        "attribution": args.attribution,
        "source_uri": args.source_uri,
        "sha256": hashlib.sha256(raw).hexdigest(),
        "warning": "User-declared provenance and rights. NEXUS does not independently verify legal ownership or license compliance."
    }
    out = path.with_suffix(path.suffix + ".manifest.json")
    out.write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    print(f"Wrote {out}")


if __name__ == "__main__":
    main()
