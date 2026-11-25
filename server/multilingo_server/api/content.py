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


@router.get("/packs")
def list_packs(svc: Services = Depends(services)):
    return _index(svc)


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
