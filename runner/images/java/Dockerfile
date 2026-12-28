# Base image for sandboxes. Built for the limits in Reference section 18: non-root, read-only root file
# system, no added capabilities. The runner mounts writable space at /tmp, /home/sandbox and /workspace.
# It must hold no credentials.
FROM maven:3.9-eclipse-temurin-21@sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320

# The Maven wrapper reads MAVEN_CONFIG as command line options, but the base image sets it to a folder.
ENV MAVEN_CONFIG=

RUN useradd --uid 10001 --create-home sandbox \
    && install -d -o sandbox -g sandbox /workspace

USER sandbox
WORKDIR /workspace
ENTRYPOINT []
CMD ["sleep", "infinity"]
