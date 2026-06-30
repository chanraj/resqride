"""Bulk-import a folder of shared ride-log CSVs into the ResQRide backend.

When a rider shares logs from the pilot app, you get a zip of CSVs named like
`ride-<rider>-<carry>-<session>-<seq>.csv`. Unzip it, then:

    python backend/import_logs.py /path/to/unzipped/logs

Each file's rider id / carry mode / session id are read from its filename and sent
to POST /api/logs. For files that don't follow that naming (e.g. a hand-made CSV),
pass --rider and --carry to tag them manually.
"""

import argparse
import re
from pathlib import Path

import httpx

VALID_CARRY = {"mounted", "pocket", "bag", "unknown"}
_NAME = re.compile(r"^ride-(?P<rider>[^-]+)-(?P<carry>[^-]+)-(?P<session>[^-]+)-\d+$")


def meta_from_name(stem: str):
    m = _NAME.match(stem)
    if not m:
        return None
    carry = m.group("carry").lower()
    return m.group("rider"), (carry if carry in VALID_CARRY else "unknown"), m.group("session")


def main() -> None:
    ap = argparse.ArgumentParser(description="Import shared ride-log CSVs into the backend.")
    ap.add_argument("directory", help="folder of .csv files (an unzipped share)")
    ap.add_argument("--base-url", default="http://localhost:8010")
    ap.add_argument("--rider", help="rider id for files that don't encode one")
    ap.add_argument("--carry", default="unknown", help="carry mode fallback")
    args = ap.parse_args()

    files = sorted(Path(args.directory).glob("*.csv"))
    if not files:
        print("no .csv files found in", args.directory)
        return

    sent = 0
    for f in files:
        meta = meta_from_name(f.stem)
        if meta:
            rider, carry, session = meta
        else:
            rider, carry, session = (args.rider or f.stem), args.carry, f.stem
        with f.open("rb") as fh:
            r = httpx.post(
                f"{args.base_url}/api/logs",
                files={"file": (f.name, fh, "text/csv")},
                data={"rider_id": rider, "carry_mode": carry, "session_id": session},
            )
        ok = r.status_code == 200
        sent += ok
        print("ok  " if ok else "FAIL", f.name, "->", r.json() if ok else r.text)

    print(f"imported {sent}/{len(files)} logs into {args.base_url}")


if __name__ == "__main__":
    main()
