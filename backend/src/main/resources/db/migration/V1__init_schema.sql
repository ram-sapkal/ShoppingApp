-- ============================================================
-- V1__init_schema.sql
-- Barcode Ecommerce Database Schema (PostgreSQL 13+)
-- Roles: ADMIN, CLIENT
-- Security: refresh tokens hashed, failed login lockouts, audit trail
-- ============================================================

CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ============================================================
-- 1. USERS
-- ============================================================
CREATE TABLE users (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name               TEXT NOT NULL CHECK (char_length(full_name) BETWEEN 2 AND 120),
    email                   TEXT NOT NULL CHECK (char_length(email) BETWEEN 5 AND 254),
    password_hash           TEXT NOT NULL,
    role                    TEXT NOT NULL CHECK (role IN ('ADMIN', 'CLIENT')),
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    failed_login_attempts   INTEGER NOT NULL DEFAULT 0 CHECK (failed_login_attempts >= 0),
    locked_until            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));

CREATE TRIGGER trg_users_updated_at
    BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ============================================================
-- 2. REFRESH TOKENS (SHA-256 hashed, supports rotation & revocation)
-- ============================================================
CREATE TABLE refresh_tokens (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash          TEXT NOT NULL UNIQUE,
    expires_at          TIMESTAMPTZ NOT NULL,
    revoked_at          TIMESTAMPTZ,
    replaced_by_hash    TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);

-- ============================================================
-- 3. BRANDS (with Brand-Level Discount Rules)
-- ============================================================
CREATE TABLE brands (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                TEXT NOT NULL CHECK (char_length(name) BETWEEN 1 AND 120),
    slug                TEXT NOT NULL CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'),
    description         TEXT CHECK (description IS NULL OR char_length(description) <= 2000),
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,

    discount_type       TEXT CHECK (discount_type IS NULL OR discount_type IN ('PERCENTAGE', 'FIXED')),
    discount_value      NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (discount_value >= 0),
    discount_is_active  BOOLEAN NOT NULL DEFAULT FALSE,
    discount_starts_at  TIMESTAMPTZ,
    discount_ends_at    TIMESTAMPTZ,

    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_brands_discount_consistency
        CHECK (discount_value = 0 OR discount_type IS NOT NULL),
    CONSTRAINT chk_brands_discount_pct
        CHECK (discount_type IS NULL OR discount_type <> 'PERCENTAGE' OR discount_value <= 100),
    CONSTRAINT chk_brands_discount_window
        CHECK (discount_ends_at IS NULL OR discount_starts_at IS NULL OR discount_ends_at > discount_starts_at)
);

CREATE UNIQUE INDEX uq_brands_name_lower ON brands (LOWER(name));
CREATE UNIQUE INDEX uq_brands_slug_lower ON brands (LOWER(slug));

CREATE TRIGGER trg_brands_updated_at
    BEFORE UPDATE ON brands
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ============================================================
-- 4. CATEGORIES
-- ============================================================
CREATE TABLE categories (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        TEXT NOT NULL CHECK (char_length(name) BETWEEN 1 AND 120),
    slug        TEXT NOT NULL CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'),
    parent_id   UUID REFERENCES categories(id) ON DELETE SET NULL,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_categories_name_lower ON categories (LOWER(name));
CREATE UNIQUE INDEX uq_categories_slug_lower ON categories (LOWER(slug));
CREATE INDEX idx_categories_parent ON categories (parent_id);

CREATE TRIGGER trg_categories_updated_at
    BEFORE UPDATE ON categories
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ============================================================
-- 5. PRODUCTS
-- ============================================================
CREATE TABLE products (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    barcode                 TEXT NOT NULL CHECK (barcode ~ '^[A-Za-z0-9\-_]{3,64}$'),
    name                    TEXT NOT NULL CHECK (char_length(name) BETWEEN 1 AND 200),
    description             TEXT CHECK (description IS NULL OR char_length(description) <= 4000),
    brand_id                UUID NOT NULL REFERENCES brands(id) ON DELETE RESTRICT,
    category_id             UUID NOT NULL REFERENCES categories(id) ON DELETE RESTRICT,
    size                    TEXT CHECK (size IS NULL OR char_length(size) <= 40),
    stock_qty               INTEGER NOT NULL DEFAULT 0 CHECK (stock_qty >= 0),
    price                   NUMERIC(12, 2) NOT NULL CHECK (price >= 0),

    discount_type           TEXT CHECK (discount_type IS NULL OR discount_type IN ('PERCENTAGE', 'FIXED')),
    discount_value          NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (discount_value >= 0),
    discount_is_active      BOOLEAN NOT NULL DEFAULT FALSE,
    discount_starts_at      TIMESTAMPTZ,
    discount_ends_at        TIMESTAMPTZ,

    exclude_brand_discount  BOOLEAN NOT NULL DEFAULT FALSE,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_products_discount_consistency
        CHECK (discount_value = 0 OR discount_type IS NOT NULL),
    CONSTRAINT chk_products_discount_pct
        CHECK (discount_type IS NULL OR discount_type <> 'PERCENTAGE' OR discount_value <= 100),
    CONSTRAINT chk_products_discount_window
        CHECK (discount_ends_at IS NULL OR discount_starts_at IS NULL OR discount_ends_at > discount_starts_at)
);

CREATE UNIQUE INDEX uq_products_barcode ON products (barcode);
CREATE INDEX idx_products_brand ON products (brand_id) WHERE is_active = TRUE;
CREATE INDEX idx_products_category ON products (category_id) WHERE is_active = TRUE;
CREATE INDEX idx_products_size ON products (size) WHERE is_active = TRUE;
CREATE INDEX idx_products_price ON products (price) WHERE is_active = TRUE;
CREATE INDEX idx_products_created_at ON products (created_at DESC) WHERE is_active = TRUE;

CREATE TRIGGER trg_products_updated_at
    BEFORE UPDATE ON products
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ============================================================
-- 6. PRODUCT IMAGES (Sanitized Base64 stored in dedicated table)
-- ============================================================
CREATE TABLE product_images (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id        UUID NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    mime_type         TEXT NOT NULL CHECK (mime_type IN ('image/jpeg', 'image/png', 'image/webp')),
    image_base64      TEXT NOT NULL,
    thumbnail_base64  TEXT,
    file_size_bytes   INTEGER NOT NULL CHECK (file_size_bytes > 0 AND file_size_bytes <= 2097152),
    is_primary        BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order        INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
    alt_text          TEXT CHECK (alt_text IS NULL OR char_length(alt_text) <= 255),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_product_images_product ON product_images (product_id, sort_order);
CREATE UNIQUE INDEX uq_product_primary_image
    ON product_images (product_id) WHERE is_primary = TRUE;

-- ============================================================
-- 7. BRAND DISCOUNT HISTORY (Audit Trail)
-- ============================================================
CREATE TABLE brand_discount_history (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    brand_id            UUID NOT NULL REFERENCES brands(id) ON DELETE CASCADE,
    changed_by          UUID REFERENCES users(id) ON DELETE SET NULL,
    old_discount_type   TEXT,
    old_discount_value  NUMERIC(12, 2),
    new_discount_type   TEXT,
    new_discount_value  NUMERIC(12, 2),
    starts_at           TIMESTAMPTZ,
    ends_at             TIMESTAMPTZ,
    note                TEXT CHECK (note IS NULL OR char_length(note) <= 500),
    changed_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_brand_discount_history_brand
    ON brand_discount_history (brand_id, changed_at DESC);

-- ============================================================
-- 8. SECURITY AUDIT LOGS
-- ============================================================
CREATE TABLE security_audit_logs (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID REFERENCES users(id) ON DELETE SET NULL,
    action      TEXT NOT NULL,
    resource    TEXT,
    ip_address  TEXT,
    outcome     TEXT NOT NULL CHECK (outcome IN ('SUCCESS', 'FAILURE', 'DENIED')),
    details     TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_security_audit_logs_created ON security_audit_logs (created_at DESC);
CREATE INDEX idx_security_audit_logs_user ON security_audit_logs (user_id, created_at DESC);

-- ============================================================
-- 9. DYNAMIC CATALOG VIEW (Best Discount Wins)
-- ============================================================
CREATE OR REPLACE VIEW v_catalog_products AS
WITH evaluated AS (
    SELECT
        p.id,
        p.barcode,
        p.name,
        p.description,
        p.size,
        p.stock_qty,
        p.price AS original_price,
        p.exclude_brand_discount,
        p.is_active,
        p.created_at,
        p.updated_at,

        b.id   AS brand_id,
        b.name AS brand_name,
        b.slug AS brand_slug,
        b.discount_type  AS brand_discount_type,
        b.discount_value AS brand_discount_value,

        c.id   AS category_id,
        c.name AS category_name,
        c.slug AS category_slug,

        p.discount_type  AS product_discount_type,
        p.discount_value AS product_discount_value,

        CASE
            WHEN NOT p.exclude_brand_discount
             AND b.discount_is_active = TRUE
             AND b.discount_value > 0
             AND (b.discount_starts_at IS NULL OR b.discount_starts_at <= NOW())
             AND (b.discount_ends_at   IS NULL OR b.discount_ends_at   >= NOW())
            THEN CASE
                WHEN b.discount_type = 'PERCENTAGE'
                    THEN ROUND(p.price * b.discount_value / 100.0, 2)
                ELSE LEAST(p.price, b.discount_value)
            END
            ELSE 0::NUMERIC(12, 2)
        END AS brand_discount_amount,

        CASE
            WHEN p.discount_is_active = TRUE
             AND p.discount_value > 0
             AND (p.discount_starts_at IS NULL OR p.discount_starts_at <= NOW())
             AND (p.discount_ends_at   IS NULL OR p.discount_ends_at   >= NOW())
            THEN CASE
                WHEN p.discount_type = 'PERCENTAGE'
                    THEN ROUND(p.price * p.discount_value / 100.0, 2)
                ELSE LEAST(p.price, p.discount_value)
            END
            ELSE 0::NUMERIC(12, 2)
        END AS product_discount_amount
    FROM products p
    JOIN brands b     ON b.id = p.brand_id AND b.is_active = TRUE
    JOIN categories c ON c.id = p.category_id AND c.is_active = TRUE
    WHERE p.is_active = TRUE
)
SELECT
    e.id,
    e.barcode,
    e.name,
    e.description,
    e.size,
    e.stock_qty,
    e.original_price,
    e.exclude_brand_discount,
    e.created_at,
    e.updated_at,
    e.brand_id,
    e.brand_name,
    e.brand_slug,
    e.brand_discount_type,
    e.brand_discount_value,
    e.category_id,
    e.category_name,
    e.category_slug,
    e.product_discount_type,
    e.product_discount_value,
    e.brand_discount_amount,
    e.product_discount_amount,
    CASE
        WHEN e.product_discount_amount = 0 AND e.brand_discount_amount = 0 THEN 'NONE'
        WHEN e.brand_discount_amount > e.product_discount_amount THEN 'BRAND'
        ELSE 'PRODUCT'
    END AS discount_source,
    GREATEST(e.product_discount_amount, e.brand_discount_amount) AS effective_discount_amount,
    CASE
        WHEN e.original_price > 0
        THEN ROUND(GREATEST(e.product_discount_amount, e.brand_discount_amount) * 100.0 / e.original_price, 1)
        ELSE 0::NUMERIC(5, 1)
    END AS effective_discount_percent,
    GREATEST(0::NUMERIC(12, 2), e.original_price - GREATEST(e.product_discount_amount, e.brand_discount_amount)) AS final_price,
    CASE
        WHEN e.stock_qty = 0 THEN 'OUT_OF_STOCK'
        WHEN e.stock_qty <= 5 THEN 'LOW_STOCK'
        ELSE 'IN_STOCK'
    END AS stock_status,
    img.id AS primary_image_id,
    img.mime_type AS primary_image_mime_type
FROM evaluated e
LEFT JOIN product_images img
    ON img.product_id = e.id AND img.is_primary = TRUE;
