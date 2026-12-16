FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    HF_HOME=/app/data/models

WORKDIR /app

COPY pyproject.toml ./
COPY app ./app
# Opt-in for networks that drop the large post-quantum TLS hello of OpenSSL 3.5
# (pip then times out to pypi.org): docker build --build-arg PIP_TLS_GROUPS=X25519:secp256r1
# Only the pip install line is affected; the runtime is untouched.
ARG PIP_TLS_GROUPS=""
RUN if [ -n "$PIP_TLS_GROUPS" ]; then \
        printf 'openssl_conf=o\n[o]\nssl_conf=s\n[s]\nsystem_default=sd\n[sd]\nGroups=%s\n' \
            "$PIP_TLS_GROUPS" > /tmp/o.cnf && OPENSSL_CONF=/tmp/o.cnf pip install ".[stt]"; \
    else pip install ".[stt]"; fi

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
