from fastapi import FastAPI

from app.api.events import router as events_router

app = FastAPI(title="ResQRide Crash Alert Backend")
app.include_router(events_router, prefix="/api")
