FROM python:3.13-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

WORKDIR /opt/cargo-agent

COPY pyproject.toml ./
COPY app ./app
COPY resources ./resources
RUN pip install --no-cache-dir .

RUN useradd --create-home --uid 10001 cargo \
    && mkdir -p /opt/cargo-agent/data \
    && chown -R cargo:cargo /opt/cargo-agent
USER cargo

EXPOSE 8110
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8110"]
