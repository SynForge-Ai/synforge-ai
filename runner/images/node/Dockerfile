# Base image for sandboxes. Built for the limits in Reference section 18: non-root, read-only root file
# system, no added capabilities. The runner mounts writable space at /tmp, /home/sandbox and /workspace.
# It must hold no credentials.
FROM node:22-bookworm-slim@sha256:c88745c2d38bc82ba20d2bdfdb18423b1d2b8968dbcfc6dbae140044ed14b31e

RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates git \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --uid 10001 --create-home sandbox \
    && install -d -o sandbox -g sandbox /workspace

USER sandbox
WORKDIR /workspace
ENTRYPOINT []
CMD ["sleep", "infinity"]
