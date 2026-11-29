import asyncio
import hashlib
import json
import logging
import signal
import traceback
from datetime import timedelta
from uuid import uuid4

from sqlalchemy import text

from app.ai import recommend
from app.config import settings
from app.crawler import crawl
from app.db import Audit, Control, now, session_factory
from app.jobs import Cancelled, LostLease, checkpoint, claim

log = logging.getLogger("signal.worker")


async def politeness(site, delay=1, reserve_only=False):
    control_name = "origin:" + hashlib.sha256(site.encode()).hexdigest()
    while True:
        with session_factory().begin() as db:
            db.execute(text("SELECT pg_advisory_xact_lock(9483723)"))
            state = db.get(Control, control_name)
            current = now()
            ready = state.data.get("next", "") if state else ""
            if reserve_only or ready <= current.isoformat():
                if not state:
                    state = Control(name=control_name)
                    db.add(state)
                next_time = (current + timedelta(seconds=max(1, delay))).isoformat()
                state.data = {"next": max(ready, next_time)}
                return
        await asyncio.sleep(0.25)


async def execute(claimed):
    with session_factory()() as db:
        audit = db.get(Audit, claimed["audit_id"])
        url, options, report = audit.url, audit.options, audit.report

    async def progress(phase, current):
        checkpoint(claimed, phase, current)

    async def heartbeat():
        while True:
            await asyncio.sleep(10)
            checkpoint(claimed)

    beat = asyncio.create_task(heartbeat())
    work = None
    try:
        if claimed["kind"] == "audit":
            work = asyncio.create_task(
                crawl(
                    url,
                    settings(),
                    options.get("exclusions", []),
                    progress,
                    before_request=politeness,
                )
            )
        else:
            work = asyncio.create_task(recommend(report))
        done, _ = await asyncio.wait(
            [work, beat],
            timeout=settings().audit_deadline_seconds,
            return_when=asyncio.FIRST_COMPLETED,
        )
        if not done:
            checkpoint(
                claimed, "Audit time limit reached · available evidence preserved", finish="partial"
            )
            return
        if beat in done:
            await beat
        result = await work
        if claimed["kind"] == "audit":
            partial = result["extended"]["provisional"]
            checkpoint(
                claimed,
                "Audit complete · review coverage",
                result,
                finish="partial" if partial else "completed",
            )
            # Recommendation job is durable and separate; a failure cannot undo measured results.
            from app.jobs import enqueue_recommendations

            if settings().llm_enabled:
                with session_factory().begin() as db:
                    current_audit = db.get(Audit, claimed["audit_id"])
                    enqueue_recommendations(db, current_audit)
        else:
            checkpoint(claimed, recommendations=result, finish="completed")
        log.info(
            json.dumps(
                {"event": "job_finished", "audit_id": claimed["audit_id"], "kind": claimed["kind"]}
            )
        )
    except Cancelled:
        checkpoint(claimed, "Cancelled · available measurements preserved", finish="cancelled")
    except LostLease:
        log.warning(json.dumps({"event": "lease_lost", "audit_id": claimed["audit_id"]}))
    except Exception as exc:
        correlation = str(uuid4())
        log.error(
            json.dumps(
                {
                    "event": "unexpected_worker_error",
                    "reference": correlation,
                    "audit_id": claimed["audit_id"],
                    "type": type(exc).__name__,
                    "frames": [
                        {"function": f.name, "line": f.lineno}
                        for f in traceback.extract_tb(exc.__traceback__)
                    ],
                }
            )
        )
        try:
            if claimed["kind"] == "audit":
                checkpoint(
                    claimed, "Audit interrupted · reference " + correlation[:8], finish="failed"
                )
            else:
                checkpoint(
                    claimed, recommendations={"status": "uncertain", "actions": []}, finish="failed"
                )
        except LostLease:
            pass
    finally:
        beat.cancel()
        if work and not work.done():
            work.cancel()
        await asyncio.gather(beat, *([work] if work else []), return_exceptions=True)


async def run():
    logging.basicConfig(level=logging.INFO)
    for logger_name in ("httpx", "httpx2", "httpcore", "google_genai"):
        logging.getLogger(logger_name).setLevel(logging.WARNING)
    stopping = asyncio.Event()
    loop = asyncio.get_running_loop()
    for sig in (signal.SIGINT, signal.SIGTERM):
        try:
            loop.add_signal_handler(sig, stopping.set)
        except NotImplementedError:
            pass
    while not stopping.is_set():
        with session_factory().begin() as db:
            state = db.get(Control, "worker-heartbeat")
            if not state:
                state = Control(name="worker-heartbeat")
                db.add(state)
            state.data = {"at": now().isoformat()}
        job = claim()
        if job:
            await execute(job)
        else:
            try:
                await asyncio.wait_for(stopping.wait(), timeout=2)
            except TimeoutError:
                pass


if __name__ == "__main__":
    asyncio.run(run())
