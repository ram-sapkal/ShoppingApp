# Barcode Shop API (Java 17 + Spring Boot 3.3 + PostgreSQL + AES-256-GCM)

Hardened ecommerce REST API with **two roles** (`ADMIN` and `CLIENT`), **PostgreSQL + Flyway migrations**, **dynamic brand-level discounts**, **sanitized Base64 image storage**, and **fail-closed AES-256-GCM request & response encryption on every `/api/**` endpoint**.

---

## Security Architecture (Defense in Depth)

- **AES-256-GCM on every `/api/**` request and response** (`AesEncryptionFilter` at outermost precedence):
  - Fresh random 96-bit IV per message, 128-bit GCM authentication tag
  - Additional Authenticated Data (AAD) binds `REQ/RES`, HTTP `method`, `path`, response `status`, `timestamp`, `nonce`, and `keyId` (prevents tampering & cross-endpoint swapping)
  - Timestamp skew check (±5 min) + bounded Caffeine nonce cache (blocks replay attacks without OOM risk)
  - Plaintext JSON bodies **and** plaintext URL query parameters are rejected with encrypted `400` responses
  - All error responses (`400`, `401`, `403`, `404`, `409`, `413`, `415`, `429`, `500`) are encrypted
  - Supports zero-downtime key rotation via `APP_AES_PREVIOUS_KEYS`
- **Authentication & RBAC** (`SecurityConfig`, `JwtService`, `AuthService`):
  - BCrypt (cost 12) password hashing
  - HS512 JWT access tokens (15-min TTL) with strict `iss`, `aud`, `exp`, `typ`, and DB-reverified active status + role
  - Opaque refresh tokens stored as SHA-256 hashes in PostgreSQL with rotation and reuse-detection revocation
  - Public registration **always** forces `role = CLIENT`; initial `ADMIN` is bootstrapped strictly from env vars
  - Failed-login lockout (5 failures -> 15-min lock) + audit trail in `security_audit_logs`
- **Input, Injection & File Hardening**:
  - 100% parameterized JPA/Criteria queries with `LIKE` wildcard escaping
  - Strict Bean Validation + `fail-on-unknown-properties: true`
  - `ImageSanitizationService`: magic-byte check (JPEG/PNG only), 2 MB limit, pre-decode dimension check (4096×4096 cap against decompression bombs), re-encoding (strips EXIF/scripts/polyglots), auto-generated 320px thumbnail Base64
  - Bounded per-IP rate limiting (`auth`: 10/min, `upload`: 20/min, general: 120/min)
  - Strict security headers (`nosniff`, `DENY`, `no-referrer`, HSTS, CSP `default-src 'none'`, `Cache-Control: no-store`)
  - Zero stack traces or SQL messages leaked to callers

> **Important Security Note:** No software can guarantee zero attacks in isolation. In production, always deploy behind **TLS (HTTPS)**, store AES/JWT/DB secrets in a secret manager (Vault/KMS), rotate keys periodically, run `mvn dependency-check` / SAST in CI, and use a least-privilege PostgreSQL account.

---

## Quick Start

### 1. Generate AES-256 and JWT-HS512 keys
```powershell
mvn -q test-compile exec:java -Dexec.mainClass="com.barcodeshop.security.crypto.CryptoCliTool" -Dexec.args="genkeys"
```

### 2. Configure environment variables
Copy [.env.example](.env.example) values into your environment (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_AES_KEY_BASE64`, `APP_JWT_SECRET_BASE64`, and optional one-time `APP_BOOTSTRAP_ADMIN_EMAIL` / `APP_BOOTSTRAP_ADMIN_PASSWORD`).

### 3. Run the application
Flyway automatically applies [V1__init_schema.sql](src/main/resources/db/migration/V1__init_schema.sql) to PostgreSQL on startup.
```powershell
mvn spring-boot:run
```

### 4. Encrypt requests / decrypt responses for testing
```powershell
# Encrypt a POST body
mvn -q compile exec:java -Dexec.mainClass="com.barcodeshop.security.crypto.CryptoCliTool" -Dexec.args="encrypt <AES_KEY_B64> v1 POST /api/v1/auth/login {\"email\":\"admin@shop.local\",\"password\":\"YourStrongPassword123\"}"

# Encrypt GET query params -> send as header X-Encrypted-Query: <output>
mvn -q compile exec:java -Dexec.mainClass="com.barcodeshop.security.crypto.CryptoCliTool" -Dexec.args="encrypt-query <AES_KEY_B64> v1 GET /api/v1/catalog/products q=nike&page=1"

# Decrypt a response envelope
mvn -q compile exec:java -Dexec.mainClass="com.barcodeshop.security.crypto.CryptoCliTool" -Dexec.args="decrypt-response <AES_KEY_B64> v1 POST /api/v1/auth/login 200 '<ENVELOPE_JSON>'"
```

---

## Endpoint Summary

| Group | Method | Path | Access |
| :--- | :--- | :--- | :--- |
| Auth | `POST` | `/api/v1/auth/register` | Public (creates `CLIENT`) |
| Auth | `POST` | `/api/v1/auth/login` | Public |
| Auth | `POST` | `/api/v1/auth/refresh` | Public (rotates token) |
| Auth | `POST` | `/api/v1/auth/logout` | `ADMIN` / `CLIENT` |
| Auth | `GET` | `/api/v1/auth/me` | `ADMIN` / `CLIENT` |
| Catalog | `GET` | `/api/v1/catalog/products` | `ADMIN` / `CLIENT` |
| Catalog | `GET` | `/api/v1/catalog/products/{id}` | `ADMIN` / `CLIENT` |
| Catalog | `GET` | `/api/v1/catalog/products/barcode/{barcode}` | `ADMIN` / `CLIENT` |
| Catalog | `GET` | `/api/v1/catalog/brands` | `ADMIN` / `CLIENT` |
| Catalog | `GET` | `/api/v1/catalog/categories` | `ADMIN` / `CLIENT` |
| Catalog | `GET` | `/api/v1/catalog/filters` | `ADMIN` / `CLIENT` |
| Images | `GET` | `/api/v1/images/{imageId}` | `ADMIN` / `CLIENT` |
| Admin | `POST/GET/PATCH/DELETE` | `/api/v1/admin/products[/{id}]` | `ADMIN` |
| Admin | `PATCH` | `/api/v1/admin/products/{id}/stock` | `ADMIN` |
| Admin | `POST/PATCH/DELETE` | `/api/v1/admin/products/{id}/images[/{imageId}]` | `ADMIN` |
| Admin | `POST/GET/PATCH` | `/api/v1/admin/brands[/{id}]` | `ADMIN` |
| Admin | `PUT/DELETE` | `/api/v1/admin/brands/{id}/discount` | `ADMIN` |
| Admin | `POST` | `/api/v1/admin/brands/{id}/discount/preview` | `ADMIN` |
| Admin | `GET` | `/api/v1/admin/brands/{id}/discount/history` | `ADMIN` |
| Admin | `POST/GET/PATCH/DELETE` | `/api/v1/admin/categories[/{id}]` | `ADMIN` |
| Admin | `GET` | `/api/v1/admin/dashboard/summary` | `ADMIN` |

---

## Run Tests
```powershell
mvn test
```
