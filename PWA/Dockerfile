# D Note PWA: the web app is built once, then served by a small Node server with SQLite inside.
# Built from the repository root, which holds the voice model of the Android app:
#   docker build -f PWA/Dockerfile .

FROM node:24-alpine AS voice
COPY PWA/casaos/modello.sh app/src/main/assets/vosk-model-small-it-0.22.zip /src/
RUN sh /src/modello.sh /src/vosk-model-small-it-0.22.zip /model

FROM node:24-alpine AS web
WORKDIR /src
COPY PWA/web/package.json PWA/web/package-lock.json ./web/
RUN cd web && npm ci --no-audit --no-fund
COPY PWA/shared ./shared
COPY PWA/web ./web
RUN cd web && npm run build

FROM node:24-alpine
RUN apk add --no-cache openssl tini
WORKDIR /app
COPY PWA/server/package.json ./server/
COPY PWA/shared ./shared
COPY PWA/server/src ./server/src
COPY --from=web /src/server/public ./server/public
COPY --from=voice /model ./server/public/model
COPY PWA/casaos/docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN chmod +x /usr/local/bin/docker-entrypoint.sh
ENV NODE_ENV=production DATA_DIR=/data PORT=8080 HTTPS_PORT=8443
EXPOSE 8080 8443
VOLUME /data
HEALTHCHECK --interval=60s --timeout=5s --start-period=20s CMD wget -qO- http://127.0.0.1:8080/api/session >/dev/null || exit 1
ENTRYPOINT ["/sbin/tini", "--", "docker-entrypoint.sh"]
CMD ["node", "--disable-warning=ExperimentalWarning", "server/src/main.ts"]
