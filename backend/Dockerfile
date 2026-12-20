# ============================================================
# Multi-stage hardened Dockerfile for Barcode Shop Java API
# Build: docker build -t barcode-shop-backend ./backend
# ============================================================

# ---------- Stage 1: Maven Build ----------
FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build

# Cache dependencies first for faster rebuilds
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests \
    && cp target/*.jar /build/app.jar

# ---------- Stage 2: Minimal Non-Root Runtime ----------
FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app

# Create non-root system user
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=builder --chown=appuser:appgroup /build/app.jar /app/app.jar

# Safe production defaults (override DB/AES/JWT/CORS via runtime env vars)
ENV SPRING_PROFILES_ACTIVE=prod \
    APP_SECURITY_DEBUG_CRYPTO_ENDPOINTS_ENABLED=false \
    SERVER_PORT=8080 \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

USER appuser
EXPOSE 8080

# TCP readiness probe (works with strict Spring Security denyAll without exposing Actuator)
HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
    CMD sh -c 'nc -z 127.0.0.1 "${PORT:-${SERVER_PORT:-8080}}"' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=${PORT:-${SERVER_PORT:-8080}} -jar /app/app.jar"]
