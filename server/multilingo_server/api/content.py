"""Serves compiled content packs (built by tools/content/compile.py) for offline download."""
from __future__ import annotations

import json
import re

from fastapi import APIRouter, Depends, Header, HTTPException, Response, status
from fastapi.responses import FileResponse

from ..deps import Services, services

router = APIRouter(prefix="/v1/content", tags=["content"])
_PACK_ID = re.compile(r"^[a-z0-9][a-z0-9-]{0,63}$")


def _index(svc: Services) -> dict:
    path = svc.settings.content_packs_dir / "index.json"
    if not path.is_file():
        return {"format": 2, "packs": []}
    return json.loads(path.read_text(encoding="utf-8"))


@router.get("/languages")
def list_languages(svc: Services = Depends(services)):
    """Language registry: every language usable as learning, native, interface or explanation language."""
    return list(svc.catalog.languages.values())


@router.get("/courses")
def list_courses(svc: Services = Depends(services)):
    """Courses (one per learning language) with per-explanation-language coverage."""
    return list(svc.catalog.courses.values())


@router.get("/packs")
def list_packs(course: str | None = None, explain: str | None = None, include_incomplete: bool = False,
               svc: Services = Depends(services)):
    index = _index(svc)
    packs = [p for p in index.get("packs", [])
             if (course is None or p.get("course") == course) and (explain is None or p.get("explain") == explain)
             and (include_incomplete or p.get("complete", True))]
    return {"format": index.get("format"), "packs": packs}


@router.get("/packs/{pack_id}")
def get_pack(pack_id: str, if_none_match: str | None = Header(default=None), svc: Services = Depends(services)):
    if not _PACK_ID.match(pack_id):
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Unknown pack")
    entry = next((p for p in _index(svc)["packs"] if p["id"] == pack_id), None)
    if entry is None:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Unknown pack")
    etag = f'"{entry["sha256"]}"'
    if if_none_match == etag:
        return Response(status_code=304, headers={"ETag": etag})
    path = (svc.settings.content_packs_dir / entry["file"]).resolve()
    if svc.settings.content_packs_dir.resolve() not in path.parents or not path.is_file():
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Unknown pack")
    return FileResponse(path, media_type="application/json", headers={"ETag": etag, "Cache-Control": "no-cache"})
