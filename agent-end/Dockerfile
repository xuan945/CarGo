FROM python:3.13-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1

RUN useradd --system --uid 10001 --create-home cargo
WORKDIR /app

COPY pyproject.toml ./
COPY app ./app
RUN pip install .

RUN mkdir -p /app/data && chown -R cargo:cargo /app
USER cargo

EXPOSE 8210
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8210"]
