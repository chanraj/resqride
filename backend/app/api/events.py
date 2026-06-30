from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session

from app.db import get_db
from app.models.event import CrashEvent, CrashEventRecord
from app.services.notify import notify_ops_and_emergency_contact

router = APIRouter()


@router.post("/events/crash")
def report_crash(event: CrashEvent, db: Session = Depends(get_db)):
    record = CrashEventRecord(
        rider_id=event.rider_id,
        timestamp=event.timestamp,
        latitude=event.latitude,
        longitude=event.longitude,
        sensor_snippet=event.sensor_snippet,
    )
    db.add(record)
    db.commit()
    db.refresh(record)

    notify_ops_and_emergency_contact(event, db, record)

    return {"status": "received", "event_id": record.id}


@router.get("/events")
def list_events(db: Session = Depends(get_db)):
    records = db.query(CrashEventRecord).order_by(CrashEventRecord.id.desc()).all()
    return [
        {
            "id": r.id,
            "rider_id": r.rider_id,
            "timestamp": r.timestamp,
            "latitude": r.latitude,
            "longitude": r.longitude,
            "notified_at": r.notified_at,
        }
        for r in records
    ]
