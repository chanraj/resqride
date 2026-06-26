from fastapi import APIRouter

from app.models.event import CrashEvent
from app.services.notify import notify_ops_and_emergency_contact

router = APIRouter()


@router.post("/events/crash")
def report_crash(event: CrashEvent):
    notify_ops_and_emergency_contact(event)
    return {"status": "received"}
