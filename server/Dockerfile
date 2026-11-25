# Production-style image for the MultiLingo API (CPU only; AI runs via providers).
FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PIP_NO_CACHE_DIR=1
WORKDIR /app

COPY pyproject.toml ./
COPY multilingo_server ./multilingo_server
COPY alembic ./alembic
COPY alembic.ini ./
RUN pip install . && useradd --create-home --uid 10001 app
USER app

EXPOSE 8000
# Apply migrations, then serve. Behind a reverse proxy (TLS) in production.
CMD ["sh", "-c", "alembic upgrade head && uvicorn multilingo_server.main:app_factory --factory --host 0.0.0.0 --port 8000 --proxy-headers"]
