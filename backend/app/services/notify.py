from app.models.event import CrashEvent


def notify_ops_and_emergency_contact(event: CrashEvent) -> None:
    # TODO: wire to ops dashboard push + SMS gateway once those integrations are chosen
    pass
