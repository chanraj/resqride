from sqlalchemy import Column, DateTime, Integer, String

from app.db import Base


class RideLogRecord(Base):
    """A raw sensor-log file uploaded from a rider's device during the pilot.

    carry_mode (mounted / pocket / bag) is the field that makes this data usable:
    pocket-carried phones report the rider's leg, not the bike, so the two must be
    analyzed separately (see docs/build-context.md and the pilot notes)."""

    __tablename__ = "ride_logs"

    id = Column(Integer, primary_key=True, index=True)
    rider_id = Column(String, index=True, nullable=False)
    carry_mode = Column(String, nullable=False)
    device_model = Column(String, nullable=True)
    session_id = Column(String, index=True, nullable=False)
    filename = Column(String, nullable=False)
    sample_count = Column(Integer, nullable=False, default=0)
    uploaded_at = Column(DateTime, nullable=False)
