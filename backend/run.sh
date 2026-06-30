#!/usr/bin/env bash
# Run the ResQRide backend on port 8010 (Arcus uses 8000, so we avoid the clash).
# Extra args are passed through, e.g. ./run.sh --host 0.0.0.0
set -e
cd "$(dirname "$0")"
exec uvicorn app.main:app --reload --port 8010 "$@"
