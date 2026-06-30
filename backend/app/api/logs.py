import re
from datetime import datetime, timezone
from pathlib import Path

from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile
from pydantic import BaseModel
from sqlalchemy.orm import Session

from app.csv_log import CsvParseError, parse_sensor_csv
from app.db import get_db
from app.detection import Thresholds, replay_stream
from app.models.ride_log import RideLogRecord

router = APIRouter()

UPLOAD_DIR = Path(__file__).resolve().parents[1] / "uploaded_logs"
VALID_CARRY = {"mounted", "pocket", "bag", "unknown"}
_UNSAFE = re.compile(r"[^A-Za-z0-9_.-]")


def _safe(value: str) -> str:
    return _UNSAFE.sub("_", value)[:64] or "unknown"


@router.post("/logs")
async def upload_log(
    file: UploadFile = File(...),
    rider_id: str = Form(...),
    carry_mode: str = Form("unknown"),
    session_id: str = Form(...),
    device_model: str = Form(None),
    db: Session = Depends(get_db),
):
    """Stores a raw sensor-log CSV uploaded from a rider's device, tagged with how
    the phone was carried so mounted vs pocket data can be separated later."""
    carry = carry_mode.lower()
    if carry not in VALID_CARRY:
        raise HTTPException(status_code=400, detail=f"carry_mode must be one of {sorted(VALID_CARRY)}")

    raw = await file.read()
    try:
        text = raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        raise HTTPException(status_code=400, detail="File is not valid UTF-8 text")

    try:
        accel, _, _, _ = parse_sensor_csv(text)
    except CsvParseError as e:
        raise HTTPException(status_code=400, detail=str(e))

    UPLOAD_DIR.mkdir(parents=True, exist_ok=True)
    safe_name = f"{_safe(rider_id)}__{_safe(session_id)}.csv"
    (UPLOAD_DIR / safe_name).write_text(text, encoding="utf-8")

    record = RideLogRecord(
        rider_id=rider_id,
        carry_mode=carry,
        device_model=device_model,
        session_id=session_id,
        filename=safe_name,
        sample_count=len(accel),
        uploaded_at=datetime.now(timezone.utc),
    )
    db.add(record)
    db.commit()
    db.refresh(record)
    return {"status": "stored", "log_id": record.id, "sample_count": record.sample_count}


@router.get("/logs")
def list_logs(db: Session = Depends(get_db)):
    rows = db.query(RideLogRecord).order_by(RideLogRecord.id.desc()).all()
    return [
        {
            "id": r.id,
            "rider_id": r.rider_id,
            "carry_mode": r.carry_mode,
            "device_model": r.device_model,
            "session_id": r.session_id,
            "sample_count": r.sample_count,
            "uploaded_at": r.uploaded_at,
        }
        for r in rows
    ]


class StoredReplayRequest(BaseModel):
    window_size: int = 50
    accel_spike: float = 25.0
    tilt_change: float = 45.0
    stillness_speed: float = 1.0
    stillness_samples: int = 5


@router.post("/logs/{log_id}/replay")
def replay_stored_log(log_id: int, req: StoredReplayRequest, db: Session = Depends(get_db)):
    """Replays an already-uploaded log through the detector — same response shape as
    POST /api/replay, so the dashboard chart renders it unchanged."""
    record = db.get(RideLogRecord, log_id)
    if record is None:
        raise HTTPException(status_code=404, detail="log not found")

    path = UPLOAD_DIR / record.filename
    if not path.exists():
        raise HTTPException(status_code=410, detail="log file is missing on disk")

    try:
        accel, tilt, speed, times = parse_sensor_csv(path.read_text(encoding="utf-8"))
    except CsvParseError as e:
        raise HTTPException(status_code=400, detail=str(e))

    thresholds = Thresholds(
        accel_spike=req.accel_spike,
        tilt_change=req.tilt_change,
        stillness_speed=req.stillness_speed,
        stillness_samples=req.stillness_samples,
    )
    windows = replay_stream(accel, tilt, speed, thresholds, window_size=req.window_size)
    samples = [
        {"t": times[i], "accel": accel[i], "tilt": tilt[i], "speed": speed[i]}
        for i in range(len(accel))
    ]
    return {
        "filename": record.filename,
        "carry_mode": record.carry_mode,
        "sample_count": len(accel),
        "window_size": req.window_size,
        "window_count": len(windows),
        "fired_count": sum(1 for w in windows if w["fired"]),
        "windows": windows,
        "samples": samples,
    }
