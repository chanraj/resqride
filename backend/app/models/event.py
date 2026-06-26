from pydantic import BaseModel


class CrashEvent(BaseModel):
    rider_id: str
    timestamp: str
    latitude: float
    longitude: float
    sensor_snippet: dict
