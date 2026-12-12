# Values for every ARG are in config.json, under "build"
ARG BUILDER_IMAGE
ARG JAVA_IMAGE
ARG JAVA_IMAGE_VARIANT
ARG JAVA_VERSION

FROM ${BUILDER_IMAGE} AS builder

ARG BUILDER_PACKAGES
ARG JAVA_VERSION
ARG PAPER_VERSION
ARG PAPER_BUILD
ARG BUILD_DIR
ARG BUNDLED_PLUGINS_DIR

RUN apk add --no-cache ${BUILDER_PACKAGES}
COPY --chmod=755 scripts/download-paper.lua /usr/local/bin/

RUN download-paper.lua "${PAPER_VERSION}" "${PAPER_BUILD}" "${JAVA_VERSION}" "${BUILD_DIR}"

# Plugin jars from plugins/, loaded with --add-plugin-dir; their data still
# goes to plugins/ in the data volume
COPY plugins/ ${BUILD_DIR}/${BUNDLED_PLUGINS_DIR}/
RUN find "${BUILD_DIR}/${BUNDLED_PLUGINS_DIR}" -type f ! -name '*.jar' -delete

# ── Runtime ──
FROM ${JAVA_IMAGE}:${JAVA_VERSION}-${JAVA_IMAGE_VARIANT}

ARG RUNTIME_PACKAGES
ARG BUILD_DIR
ARG BUNDLED_PLUGINS_DIR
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
    RUN_USER=${RUN_USER} \
    BUNDLED_PLUGINS_DIR=${BUNDLED_PLUGINS_DIR}

WORKDIR ${SERVER_DIR}

VOLUME ${DATA_DIR}
EXPOSE ${SERVER_PORT}

ENTRYPOINT ["/usr/local/bin/entrypoint.lua"]
