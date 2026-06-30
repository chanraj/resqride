from pathlib import Path

from fastapi import FastAPI
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles

from app.api.events import router as events_router
from app.api.logs import router as logs_router
from app.api.replay import router as replay_router
from app.api.simulate import router as simulate_router
from app.db import Base, engine
from app.models import event, ride_log  # noqa: F401  register models before create_all

Base.metadata.create_all(bind=engine)

app = FastAPI(title="ResQRide Crash Alert Backend")
app.include_router(events_router, prefix="/api")
app.include_router(simulate_router, prefix="/api")
app.include_router(replay_router, prefix="/api")
app.include_router(logs_router, prefix="/api")

STATIC_DIR = Path(__file__).parent / "static"
app.mount("/static", StaticFiles(directory=STATIC_DIR), name="static")


@app.get("/")
def dashboard():
    """Browser test harness: detection tuner + live ops dashboard."""
    return FileResponse(STATIC_DIR / "index.html")


# Port 8010 (not the uvicorn default 8000) so ResQRide doesn't clash with Arcus,
# which runs on 8000. Run with `python -m app.main` or `./run.sh`.
if __name__ == "__main__":
    import uvicorn

    uvicorn.run("app.main:app", host="127.0.0.1", port=8010, reload=True)
