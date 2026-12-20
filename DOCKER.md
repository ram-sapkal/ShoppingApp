# Deployment Guide — Separate Docker Containers & Admin APK

Three independent deployment targets:
1. **Spring Boot Backend (`backend/Dockerfile`)** → container on port `8080` (supports `$PORT` on Render/Railway/Cloud Run)
2. **Client Web Storefront (`client-web/Dockerfile`)** → unprivileged Nginx container on port `8080`
3. **Admin App (`app/`)** → standalone Android release APK

---

## 1. Backend Container (`backend/`)

```powershell
# Build (from ShopingApp root)
docker build -t barcode-shop-backend ./backend

# Run (connected to Neon PostgreSQL — no hardcoded secrets)
docker run -d --name barcode-backend -p 8081:8080 `
  -e SPRING_PROFILES_ACTIVE=prod `
  -e DB_URL="jdbc:postgresql://<NEON_DIRECT_HOST>/neondb?sslmode=require&channelBinding=require" `
  -e DB_USERNAME="<NEON_USERNAME>" `
  -e DB_PASSWORD="<NEON_PASSWORD>" `
  -e APP_AES_KEY_ID="v1" `
  -e APP_AES_KEY_BASE64="<32_BYTE_BASE64_KEY>" `
  -e APP_JWT_SECRET_BASE64="<64_BYTE_BASE64_SECRET>" `
  -e APP_CORS_ALLOWED_ORIGINS="https://shop.yourdomain.com" `
  barcode-shop-backend
```
*(Add `-e APP_BOOTSTRAP_ADMIN_EMAIL=... -e APP_BOOTSTRAP_ADMIN_PASSWORD=...` only on first boot against an empty DB, then remove them.)*

---

## 2. Client Web Container (`client-web/`)

```powershell
# Build (VITE_* values are compiled into the static bundle)
docker build -t barcode-shop-client-web ./client-web `
  --build-arg VITE_API_BASE_URL="https://api.yourdomain.com" `
  --build-arg VITE_AES_KEY_ID="v1" `
  --build-arg VITE_AES_KEY_BASE64="<32_BYTE_BASE64_KEY>"

# Run
docker run -d --name barcode-client-web -p 5174:8080 barcode-shop-client-web
```
Health check: `GET /healthz` → `200 ok`.

---

## 3. Run Both Together (Optional Compose)

Create a gitignored root `.env` with `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_AES_KEY_ID`, `APP_AES_KEY_BASE64`, `APP_JWT_SECRET_BASE64`, `APP_CORS_ALLOWED_ORIGINS`, and `VITE_API_BASE_URL`, then:

```powershell
docker compose --env-file .env up --build -d
```

---

## 4. Admin Android APK (`app/`)

Once Android SDK **36** is installed (`flutter doctor --android-licenses`):

```powershell
cd D:\AAA_RAM_SAPKAL\BarcodeShoppngApp\ShopingApp\app
flutter build apk --release `
  --dart-define=API_BASE_URL="https://api.yourdomain.com" `
  --dart-define=AES_KEY_ID="v1" `
  --dart-define=AES_KEY_BASE64="<32_BYTE_BASE64_KEY>"
```
Output APK: `app/build/app/outputs/flutter-apk/app-release.apk`.

*(Release builds enforce HTTPS-only — `usesCleartextTraffic` is restricted to `android/app/src/debug/`.)*
