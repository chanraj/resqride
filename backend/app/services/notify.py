import logging
from datetime import datetime, timezone

from sqlalchemy.orm import Session

from app.models.event import CrashEvent, CrashEventRecord

logger = logging.getLogger("resqride.notify")


def _push_to_ops_dashboard(event: CrashEvent) -> None:
    # TODO: wire to real ops dashboard push (websocket/webhook) once chosen.
    logger.info("ops dashboard alert: rider=%s lat=%s lon=%s", event.rider_id, event.latitude, event.longitude)


def _send_emergency_contact_sms(event: CrashEvent) -> None:
    # TODO: wire to SMS gateway (third-party vs platform-owned infra — open question,
    # see docs/build-context.md section 8) once a partner decision is made.
    logger.info("emergency contact SMS queued for rider=%s", event.rider_id)


def notify_ops_and_emergency_contact(event: CrashEvent, db: Session, record: CrashEventRecord) -> None:
    _push_to_ops_dashboard(event)
    _send_emergency_contact_sms(event)
    record.notified_at = datetime.now(timezone.utc)
    db.commit()
