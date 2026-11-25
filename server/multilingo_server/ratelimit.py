"""Fixed-window rate limiting. Uses Redis when reachable, otherwise an in-process counter.

The in-process fallback is correct for a single API process (local development). Multi-process
deployments must run Redis so limits are shared.
"""
from __future__ import annotations

import logging
import threading
import time

log = logging.getLogger(__name__)


class RateLimiter:
    def __init__(self, redis_url: str | None):
        self._redis = None
        self._local: dict[str, tuple[int, int]] = {}
        self._lock = threading.Lock()
        if redis_url:
            try:
                import redis

                client = redis.Redis.from_url(redis_url, socket_connect_timeout=1, socket_timeout=1)
                client.ping()
                self._redis = client
            except Exception as e:  # noqa: BLE001 - any connection problem means fallback
                log.warning("Redis unavailable (%s); using in-process rate limits", type(e).__name__)

    @property
    def backend(self) -> str:
        return "redis" if self._redis is not None else "memory"

    def hit(self, key: str, limit: int, window_seconds: int = 60) -> tuple[bool, int]:
        """Counts one request. Returns (allowed, seconds until the window resets)."""
        window = int(time.time()) // window_seconds
        reset_in = window_seconds - int(time.time()) % window_seconds
        bucket = f"rl:{key}:{window}"
        if self._redis is not None:
            try:
                pipe = self._redis.pipeline()
                pipe.incr(bucket)
                pipe.expire(bucket, window_seconds + 1)
                count = int(pipe.execute()[0])
                return count <= limit, reset_in
            except Exception:  # noqa: BLE001
                log.warning("Redis error during rate limit; falling back to memory")
                self._redis = None
        with self._lock:
            w, count = self._local.get(key, (window, 0))
            count = count + 1 if w == window else 1
            self._local[key] = (window, count)
            if len(self._local) > 50_000:  # bound memory
                self._local = {k: v for k, v in self._local.items() if v[0] == window}
        return count <= limit, reset_in
