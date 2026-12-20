# ============================================================
# Multi-stage hardened Dockerfile for React Client Web Storefront
# Runs as unprivileged non-root Nginx on port 8080.
#
# Build:
#   docker build -t barcode-shop-client-web ./client-web \
#     --build-arg VITE_API_BASE_URL=https://api.yourdomain.com \
#     --build-arg VITE_AES_KEY_ID=v1 \
#     --build-arg VITE_AES_KEY_BASE64=<YOUR_32_BYTE_BASE64_KEY>
# ============================================================

# ---------- Stage 1: Build Static Bundle ----------
FROM node:22-alpine AS builder
WORKDIR /build

COPY package.json package-lock.json* ./
RUN npm ci

COPY . .

ARG VITE_API_BASE_URL=""
ARG VITE_AES_KEY_ID="v1"
ARG VITE_AES_KEY_BASE64=""
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL} \
    VITE_AES_KEY_ID=${VITE_AES_KEY_ID} \
    VITE_AES_KEY_BASE64=${VITE_AES_KEY_BASE64}

RUN npm run build

# ---------- Stage 2: Unprivileged Non-Root Nginx ----------
FROM nginxinc/nginx-unprivileged:1.27-alpine AS runtime

COPY --chown=nginx:nginx nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder --chown=nginx:nginx /build/dist /usr/share/nginx/html

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -qO- http://127.0.0.1:8080/healthz >/dev/null || exit 1

CMD ["nginx", "-g", "daemon off;"]
