from pydantic import BaseModel
from sqlalchemy import Column, DateTime, Float, Integer, String
from sqlalchemy.dialects.sqlite import JSON

from app.db import Base


class CrashEvent(BaseModel):
    rider_id: str
    timestamp: str
    latitude: float
    longitude: float
    sensor_snippet: dict


class CrashEventRecord(Base):
    __tablename__ = "crash_events"

    id = Column(Integer, primary_key=True, index=True)
    rider_id = Column(String, index=True, nullable=False)
    timestamp = Column(String, nullable=False)
    latitude = Column(Float, nullable=False)
    longitude = Column(Float, nullable=False)
    sensor_snippet = Column(JSON, nullable=False)
    notified_at = Column(DateTime, nullable=True)
