# Values for every ARG are in config.json, under "build"
ARG JAVA_IMAGE
ARG JAVA_IMAGE_VARIANT
ARG JAVA_VERSION

# The Forge installer is a Java program, so the build stage needs a JRE
FROM ${JAVA_IMAGE}:${JAVA_VERSION}-${JAVA_IMAGE_VARIANT} AS builder

ARG BUILDER_PACKAGES
ARG JAVA_VERSION
ARG MC_VERSION
ARG FORGE_VERSION
ARG BUILD_DIR

RUN apt-get update \
    && apt-get install -y --no-install-recommends ${BUILDER_PACKAGES} \
    && rm -rf /var/lib/apt/lists/*
COPY --chmod=755 scripts/download-forge.lua /usr/local/bin/

RUN download-forge.lua "${MC_VERSION}" "${FORGE_VERSION}" "${JAVA_VERSION}" "${BUILD_DIR}"

# ── Runtime ──
FROM ${JAVA_IMAGE}:${JAVA_VERSION}-${JAVA_IMAGE_VARIANT}

ARG RUNTIME_PACKAGES
ARG BUILD_DIR
ARG SERVER_DIR
ARG DATA_DIR
ARG RUN_USER
ARG SERVER_PORT

# Lua runs the entrypoint scripts; luaposix gives them exec, stat and symlinks
RUN apt-get update \
    && apt-get install -y --no-install-recommends ${RUNTIME_PACKAGES} \
    && rm -rf /var/lib/apt/lists/*

RUN install -d -o "${RUN_USER}" -g "${RUN_USER}" "${DATA_DIR}"

COPY --from=builder --chown=${RUN_USER}:${RUN_USER} ${BUILD_DIR} ${SERVER_DIR}
COPY --chmod=755 scripts/entrypoint.lua /usr/local/bin/
# Scripts shared by every server, from the "shared" build context (minecraft/shared)
COPY --chmod=755 --from=shared run-as-user.lua link-data.lua build-properties.lua /usr/local/bin/

ENV SERVER_DIR=${SERVER_DIR} \
    DATA_DIR=${DATA_DIR} \
    RUN_USER=${RUN_USER}

WORKDIR ${SERVER_DIR}

VOLUME ${DATA_DIR}
EXPOSE ${SERVER_PORT}

ENTRYPOINT ["/usr/local/bin/entrypoint.lua"]
