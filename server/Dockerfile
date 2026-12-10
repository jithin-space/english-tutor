FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    HF_HOME=/app/data/models

WORKDIR /app

COPY pyproject.toml ./
COPY app ./app
RUN pip install ".[stt]"

COPY alembic.ini ./
COPY migrations ./migrations

RUN useradd --create-home --uid 1000 tutor \
    && mkdir -p /app/data && chown tutor:tutor /app/data
USER tutor

EXPOSE 8000
HEALTHCHECK --interval=30s --timeout=5s \
    CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health')"

# Database migrations run automatically when the app starts.
CMD ["uvicorn", "app.main:app_factory", "--factory", "--host", "0.0.0.0", "--port", "8000"]
