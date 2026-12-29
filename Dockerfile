# Guardix on Render (render.yaml): the normal server (never the insecure-test build), the web app and the public site
# in one small image. Three stages: the web app (Node), the server and its programs (JDK), the runtime (JRE only).
# The server keeps its own rules (D-81, D-91): HTTPS on 127.0.0.1 only. nginx inside the image is the only listener
# on Render's $PORT and hands every request to that address (deploy/render/README.md).

FROM node:24-slim AS web
WORKDIR /src/console
COPY console/package.json console/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY console/index.html console/tsconfig.json console/vite.config.ts ./
COPY console/src ./src
RUN npm run build

FROM eclipse-temurin:21-jdk-noble AS server
WORKDIR /src/server
COPY api/openapi.yaml /src/api/openapi.yaml
COPY server/ ./
# assemble: the server jar, and the migration, partition, retention and operator setup programs with their libraries.
RUN ./gradlew --no-daemon -q assemble \
    && mkdir -p /out \
    && find build/libs -name 'classguard-server-*.jar' ! -name '*-plain.jar' -exec cp {} /out/classguard-server.jar \; \
    && cp -r build/migration-dist build/partition-dist build/retention-dist build/operator-setup-dist /out/

FROM eclipse-temurin:21-jre-noble
RUN apt-get update \
    && apt-get install -y --no-install-recommends nginx-light postgresql-client openssl ca-certificates python3 \
    && rm -rf /var/lib/apt/lists/* /etc/nginx/sites-enabled /etc/nginx/conf.d \
    && useradd --system --uid 10001 --home-dir /var/lib/guardix --shell /usr/sbin/nologin guardix \
    && install -d -o guardix -g guardix -m 700 /var/lib/guardix
COPY --from=server /out/ /opt/guardix/
COPY --from=web /src/console/dist /opt/guardix/app
COPY landing /opt/guardix/site
COPY database/setup/roles.sql database/setup/neon-roles.sh database/scripts/scram_verifier.py /opt/guardix/database/
COPY deploy/render/entrypoint.sh deploy/render/nginx.conf.template /opt/guardix/
USER guardix
WORKDIR /var/lib/guardix
ENV PORT=10000
EXPOSE 10000
ENTRYPOINT ["/opt/guardix/entrypoint.sh"]
