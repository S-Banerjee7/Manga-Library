# Optional single web service for small hosts. MySQL runs separately.
FROM node:24-alpine AS ui
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ .
RUN npm run build && grep -Fq 'Allow: /privacy.html' dist/robots.txt && test -s dist/index.html && for scene in lantern-hall reading-nook silk-bookmark star-atlas wisteria-bridge living-gallery; do \
      test -s "$(find dist/assets -name "$scene-*.webp" -print -quit)" || exit 1; \
    done && test -s dist/glyph.svg && test -s dist/robots.txt && test -s dist/info.css && grep -Fq "privacy.html" dist/about.html && grep -Fq "Glypharyn" dist/privacy.html && test -s dist/privacy.html && test -s dist/terms.html

FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app/backend
COPY backend/pom.xml backend/build-settings.xml ./
COPY backend/src src
COPY --from=ui /app/dist /app/frontend/dist
RUN mvn -s build-settings.xml -ntp -B package -Pdesktop -DskipTests

FROM eclipse-temurin:25-jre
RUN apt-get update \&\& apt-get install -y --no-install-recommends poppler-utils fonts-dejavu-core tesseract-ocr-eng tesseract-ocr util-linux \&\& rm -rf /var/lib/apt/lists/*
LABEL org.opencontainers.image.title="Glypharyn"
COPY --from=build /app/backend/target/mangavault-*.jar /app.jar
ENV COOKIE_SECURE=true \
    VAULT_MAINTENANCE=false \
    JAVA_TOOL_OPTIONS="-Xmx164m -Xss512k -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -XX:+UseSerialGC" \
    SPRING_DATASOURCE_HIKARI_IDLE_TIMEOUT=30000 \
    VAULT_IDLE_SECONDS=120 \
    SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=4 \
    SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=0 \
    SERVER_TOMCAT_THREADS_MAX=24 \
    SPRINGDOC_API_DOCS_ENABLED=false \
    SPRINGDOC_SWAGGER_UI_ENABLED=false
EXPOSE 8080
USER 10001
ENTRYPOINT ["java","-jar","/app.jar"]
