"""FastAPI application factory.  Run:  uvicorn multilingo_server.main:app_factory --factory --reload"""
from __future__ import annotations

import logging
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI
from fastapi.middleware.cors import CORSMiddleware
from sqlalchemy import text

from .catalog import CatalogStore
from .packs import PackStore
from .config import Settings, get_settings
from .db import Database
from .deps import Services, services
from .providers.llm.registry import describe, select_llm
from .ratelimit import RateLimiter

log = logging.getLogger("multilingo")


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or get_settings()

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        svc = Services(settings=settings, db=Database(settings.database_url),
                       limiter=RateLimiter(settings.redis_url), llm=select_llm(settings),
                       catalog_store=CatalogStore(settings.content_packs_dir),
                       pack_store=PackStore(settings.content_packs_dir))
        app.state.services = svc
        log.info("LLM: %s | rate limits: %s", svc.llm.reason, svc.limiter.backend)
        yield
        if svc.llm.provider is not None:
            await svc.llm.provider.aclose()
        svc.db.engine.dispose()

    app = FastAPI(title="MultiLingo API", version="0.1.0", lifespan=lifespan)
    if settings.cors_origins:
        app.add_middleware(CORSMiddleware, allow_origins=settings.cors_origins, allow_methods=["*"],
                           allow_headers=["Authorization", "Content-Type"])

    from .api import ai, auth, content, leaderboard, profiles, sync

    for r in (auth.router, profiles.router, sync.router, leaderboard.router, content.router, ai.router):
        app.include_router(r)

    @app.get("/health", tags=["health"])
    async def health(svc: Services = Depends(services)):
        try:
            with svc.db.engine.connect() as c:
                c.execute(text("SELECT 1"))
            db_ok = True
        except Exception:  # noqa: BLE001
            db_ok = False
        llm = await describe(svc.llm)
        cat = svc.catalog
        return {"status": "ok" if db_ok and cat.languages else "degraded", "database": db_ok,
                "content": {"languages": len(cat.languages), "courses": len(cat.courses)},
                "rate_limits": svc.limiter.backend,
                "ai": {"provider": llm.name, "available": llm.available, "reason": llm.reason}}

    return app


def app_factory() -> FastAPI:
    """Entry point for `uvicorn multilingo_server.main:app_factory --factory`."""
    logging.basicConfig(level=logging.INFO)
    return create_app()
