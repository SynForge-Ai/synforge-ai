# Base image for sandboxes. Built for the limits in Reference section 18: non-root, read-only root file
# system, no added capabilities. The runner mounts writable space at /tmp, /home/sandbox and /workspace.
# It must hold no credentials.
FROM python:3.12-slim-bookworm@sha256:632b142d1919e68b62ff253ce73cec78dc0ea7ae7809f096f50e36311ac3d0b2

ENV PYTHONDONTWRITEBYTECODE=1

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates git \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --uid 10001 --create-home sandbox \
    && install -d -o sandbox -g sandbox /workspace

USER sandbox
WORKDIR /workspace
ENTRYPOINT []
CMD ["sleep", "infinity"]
