# Barcode Shop Flutter App (Admin + Client Viewer)

Single Flutter codebase supporting **both roles** automatically based on login response:
- **Admin:** Dashboard KPIs, Products CRUD (camera barcode scanner, gallery/camera image → Base64, stock update, product discount, exclude from brand sale), **Brands & Brand-Level Discounts** (preview impact, apply, clear), Categories CRUD, plus live **Preview Client Storefront**.
- **Client Viewer:** Ecommerce product grid, search, filter chips (brand w/ active sale badge, category, on-sale, in-stock), sorting, barcode scan lookup, product detail gallery (Base64 images + discount breakdown).
- **Security:** Every API request body, query string (`X-Encrypted-Query`), and response is transparently encrypted/decrypted with **AES-256-GCM + random 12-byte IV + nonce + AAD** matching the Java backend (`AesGcmService`). Tokens are saved in `flutter_secure_storage` with automatic 401 refresh-token rotation.

---

## First-Time Setup (After Installing Flutter)

1. Install the Flutter SDK for Windows: https://docs.flutter.dev/get-started/install/windows
2. Verify setup:
   ```powershell
   flutter doctor
   ```
3. Generate platform folders (`android/`, `ios/`, `web/`, `windows/`) inside `app/`:
   ```powershell
   cd D:\AAA_RAM_SAPKAL\BarcodeShoppngApp\ShopingApp\app
   flutter create . --org com.barcodeshop --project-name barcode_shop_app
   flutter pub get
   ```
4. **Android permissions** (after step 3 creates `android/`):
   - Add `<uses-permission android:name="android.permission.CAMERA"/>` in `android/app/src/main/AndroidManifest.xml` (for barcode scanning & camera image capture).
   - For local `http://` testing only, add `android:usesCleartextTraffic="true"` inside `<application ...>` in `android/app/src/debug/AndroidManifest.xml` (**never** in `main/` or release builds).

---

## Run Against Your Backend (`http://localhost:8081`)

### Option 1 — Chrome Web (fastest UI test; matches default CORS `http://localhost:5173`)
```powershell
flutter run -d chrome --web-port=5173 `
  --dart-define=API_BASE_URL=http://localhost:8081 `
  --dart-define=AES_KEY_ID=v1 `
  --dart-define=AES_KEY_BASE64=<YOUR_AES_KEY_BASE64>
```

### Option 2 — Physical Android Phone via USB (best for camera barcode scan)
```powershell
adb reverse tcp:8081 tcp:8081
flutter run `
  --dart-define=API_BASE_URL=http://localhost:8081 `
  --dart-define=AES_KEY_ID=v1 `
  --dart-define=AES_KEY_BASE64=<YOUR_AES_KEY_BASE64>
```

### Option 3 — Android Emulator
```powershell
flutter run `
  --dart-define=API_BASE_URL=http://10.0.2.2:8081 `
  --dart-define=AES_KEY_ID=v1 `
  --dart-define=AES_KEY_BASE64=<YOUR_AES_KEY_BASE64>
```

### Run Unit Tests
```powershell
flutter test
```
