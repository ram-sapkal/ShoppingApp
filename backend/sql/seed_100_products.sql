-- ============================================================================
-- seed_100_products.sql
-- Wide 100-item ecommerce test dataset for `barcodeshop` (PostgreSQL 13+)
-- Safe to run in pgAdmin Query Tool OR psql (no \c meta-commands).
-- Idempotent: safe to re-run (uses ON CONFLICT DO NOTHING).
--
-- Covers:
--   * 10 Brands (4 active percentage sales, 1 active fixed sale, 5 no sale)
--   * 8 Categories (including varied ecommerce verticals)
--   * 100 unique Products with EAN-13 style barcodes (8901000000001 - 8901000000100)
--   * IN_STOCK, LOW_STOCK (1-5), and OUT_OF_STOCK (0) items
--   * PRODUCT vs BRAND vs NONE discount precedence + exclude_brand_discount = TRUE
-- ============================================================================

BEGIN;

-- ============================================================================
-- 1. BRANDS (10 brands)
-- ============================================================================
INSERT INTO brands (name, slug, description, is_active, discount_type, discount_value, discount_is_active, discount_starts_at, discount_ends_at)
VALUES
    ('Nike',   'nike',   'Performance footwear, apparel, and athletic gear',              TRUE, 'PERCENTAGE', 20.00,  TRUE,  NOW() - INTERVAL '2 days', NOW() + INTERVAL '30 days'),
    ('Adidas', 'adidas', 'Sportswear, running shoes, and lifestyle essentials',           TRUE, NULL,         0.00,   FALSE, NULL, NULL),
    ('Puma',   'puma',   'Athletic shoes, casual wear, and training accessories',         TRUE, 'FIXED',      300.00, TRUE,  NOW() - INTERVAL '1 day',  NOW() + INTERVAL '20 days'),
    ('Levis',  'levis',  'Classic denim jeans, jackets, and everyday casual apparel',     TRUE, 'PERCENTAGE', 15.00,  TRUE,  NOW() - INTERVAL '3 days', NOW() + INTERVAL '14 days'),
    ('Zara',   'zara',   'Contemporary fashion apparel, footwear, and accessories',       TRUE, 'PERCENTAGE', 10.00,  TRUE,  NOW() - INTERVAL '1 day',  NOW() + INTERVAL '10 days'),
    ('Uniqlo', 'uniqlo', 'Minimalist everyday basics, outerwear, and thermal wear',       TRUE, NULL,         0.00,   FALSE, NULL, NULL),
    ('Boat',   'boat',   'Wireless audio, earbuds, speakers, and smart wearables',        TRUE, 'PERCENTAGE', 25.00,  TRUE,  NOW() - INTERVAL '5 days', NOW() + INTERVAL '15 days'),
    ('Sony',   'sony',   'Premium headphones, speakers, and personal electronics',        TRUE, NULL,         0.00,   FALSE, NULL, NULL),
    ('Fossil', 'fossil', 'Analog watches, smartwatches, and leather everyday carry',      TRUE, NULL,         0.00,   FALSE, NULL, NULL),
    ('Nivea',  'nivea',  'Everyday skincare, body care, and grooming essentials',         TRUE, NULL,         0.00,   FALSE, NULL, NULL)
ON CONFLICT DO NOTHING;

-- Audit entries for the 5 brands seeded with active brand-level discounts
INSERT INTO brand_discount_history (brand_id, old_discount_type, old_discount_value, new_discount_type, new_discount_value, starts_at, ends_at, note)
SELECT b.id, NULL, 0.00, b.discount_type, b.discount_value, b.discount_starts_at, b.discount_ends_at, 'Initial seed dataset brand sale'
FROM brands b
WHERE b.discount_is_active = TRUE
  AND NOT EXISTS (
      SELECT 1 FROM brand_discount_history h
      WHERE h.brand_id = b.id AND h.note = 'Initial seed dataset brand sale'
  );

-- ============================================================================
-- 2. CATEGORIES (8 categories)
-- ============================================================================
INSERT INTO categories (name, slug, is_active)
VALUES
    ('Footwear',            'footwear',            TRUE),
    ('Apparel',             'apparel',             TRUE),
    ('Electronics',         'electronics',         TRUE),
    ('Watches & Wearables', 'watches-wearables',   TRUE),
    ('Bags & Luggage',      'bags-luggage',        TRUE),
    ('Sports & Fitness',    'sports-fitness',      TRUE),
    ('Beauty & Grooming',   'beauty-grooming',     TRUE),
    ('Accessories',         'accessories',         TRUE)
ON CONFLICT DO NOTHING;

-- ============================================================================
-- 3. PRODUCTS (100 distinct items)
--    Using brand_slug & category_slug lookups so UUIDs resolve automatically.
-- ============================================================================
WITH raw_products (
    barcode, name, description, brand_slug, category_slug, size, stock_qty, price,
    discount_type, discount_value, discount_is_active, exclude_brand_discount
) AS (
    VALUES
    -- -------------------- NIKE (12 items; brand sale 20% OFF) --------------------
    ('8901000000001', 'Nike Air Zoom Pegasus 41',      'Responsive everyday road running shoe',                  'nike', 'footwear',       'UK 9',     28, 11895.00, NULL,         0.00,    FALSE, FALSE),
    ('8901000000002', 'Nike Air Force 1 Low White',    'Classic leather low-top court sneaker',                  'nike', 'footwear',       'UK 8',     14,  8195.00, NULL,         0.00,    FALSE, FALSE),
    ('8901000000003', 'Nike Revolution 7',             'Lightweight beginner running shoe with foam midsole',    'nike', 'footwear',       'UK 10',     4,  3695.00, 'PERCENTAGE', 10.00,   TRUE,  FALSE), -- Brand 20% beats product 10%
    ('8901000000004', 'Nike Dunk Low Retro Panda',     'Limited edition black and white leather sneaker',        'nike', 'footwear',       'UK 9',      2,  9695.00, NULL,         0.00,    FALSE, TRUE),  -- Excluded from brand sale
    ('8901000000005', 'Nike Dri-FIT Running Tee',      'Breathable sweat-wicking athletic t-shirt',              'nike', 'apparel',        'M',        45,  1795.00, 'PERCENTAGE', 30.00,   TRUE,  FALSE), -- Product 30% beats brand 20%
    ('8901000000006', 'Nike Sportswear Club Hoodie',   'Brushed-back fleece pullover hoodie',                    'nike', 'apparel',        'L',        18,  3495.00, NULL,         0.00,    FALSE, FALSE),
    ('8901000000007', 'Nike Pro Compression Shorts',   'Stretch training shorts for gym and running',            'nike', 'sports-fitness', 'M',         0,  2195.00, NULL,         0.00,    FALSE, FALSE), -- Out of stock
    ('8901000000008', 'Nike Brasilia Training Duffel', 'Spacious gym duffel bag with ventilated shoe pocket',    'nike', 'bags-luggage',   '41L',      22,  2495.00, NULL,         0.00,    FALSE, FALSE),
    ('8901000000009', 'Nike Heritage Backpack',        'Everyday padded laptop backpack with front zip pocket',  'nike', 'bags-luggage',   '25L',      19,  2895.00, 'FIXED',      800.00,  TRUE,  FALSE), -- Product ₹800 beats brand 20% (₹579)
    ('8901000000010', 'Nike Everyday Cushioned Socks', 'Pack of 3 breathable cotton crew training socks',        'nike', 'accessories',    'L',       110,   995.00, NULL,         0.00,    FALSE, FALSE),
    ('8901000000011', 'Nike AeroBill Classic99 Cap',   'Laser-perforated moisture-wicking running cap',          'nike', 'accessories',    'One Size', 33,  1495.00, NULL,         0.00,    FALSE, FALSE),
    ('8901000000012', 'Nike Fundamental Yoga Mat',     'Non-slip 5mm cushioned yoga and stretching mat',         'nike', 'sports-fitness', '5mm',      12,  2795.00, NULL,         0.00,    FALSE, FALSE),

    -- -------------------- ADIDAS (11 items; no brand sale) --------------------
    ('8901000000013', 'Adidas Ultraboost Light',       'Energy-returning knit road running sneaker',             'adidas', 'footwear',       'UK 9',     16, 16999.00, 'PERCENTAGE', 15.00,  TRUE,  FALSE),
    ('8901000000014', 'Adidas Stan Smith Classic',     'Minimalist tennis-inspired leather sneaker',             'adidas', 'footwear',       'UK 8',     21,  8999.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000015', 'Adidas Duramo SL 2',            'Daily jogging shoe with Lightmotion cushioning',         'adidas', 'footwear',       'UK 10',    30,  4999.00, 'FIXED',      500.00, TRUE,  FALSE),
    ('8901000000016', 'Adidas Adilette Comfort Slide', 'Soft Cloudfoam recovery slide sandal',                   'adidas', 'footwear',       'UK 9',     40,  2999.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000017', 'Adidas Essentials 3-Stripes',   'Regular fit cotton crewneck jersey tee',                 'adidas', 'apparel',        'L',        55,  1699.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000018', 'Adidas Tiro 24 Track Pants',    'Tapered ankle-zip soccer training pants',                'adidas', 'apparel',        'M',         5,  3299.00, 'PERCENTAGE', 10.00,  TRUE,  FALSE), -- Low stock
    ('8901000000019', 'Adidas Own The Run Jacket',     'Water-repellent reflective running windbreaker',         'adidas', 'apparel',        'XL',        9,  5499.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000020', 'Adidas Linear Duffel Small',    'Compact gym bag with coated durable bottom',             'adidas', 'bags-luggage',   '25L',      24,  1999.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000021', 'Adidas Power VI Backpack',      'Ergonomic laptop backpack with side compression straps', 'adidas', 'bags-luggage',   '23.5L',     0,  3499.00, NULL,         0.00,   FALSE, FALSE), -- Out of stock
    ('8901000000022', 'Adidas Training Jump Rope',     'Speed skipping rope with adjustable cable length',       'adidas', 'sports-fitness', '3m',       38,  1299.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000023', 'Adidas Steel Water Bottle',     'BPA-free insulated stainless steel sport bottle',        'adidas', 'sports-fitness', '750ml',    62,  1499.00, NULL,         0.00,   FALSE, FALSE),

    -- -------------------- PUMA (11 items; brand sale FIXED ₹300 OFF) --------------------
    ('8901000000024', 'Puma Velocity Nitro 3',         'Nitrogen-infused daily trainer running shoe',            'puma', 'footwear',       'UK 9',     15, 10999.00, 'PERCENTAGE', 12.00, TRUE,  FALSE), -- Product 12% beats ₹300 fixed
    ('8901000000025', 'Puma Suede Classic XXI',        'Iconic low-top suede street sneaker',                    'puma', 'footwear',       'UK 8',     20,  6999.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000026', 'Puma Smash v2 L',               'Soft leather everyday casual court shoe',                'puma', 'footwear',       'UK 7',     27,  4499.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000027', 'Puma RS-X Reinvention',         'Retro-futuristic chunky lifestyle sneaker',              'puma', 'footwear',       'UK 10',     3,  9999.00, NULL,         0.00,  FALSE, TRUE),  -- Excluded from brand sale, low stock
    ('8901000000028', 'Puma Essentials Logo Tee',      '100% cotton classic crew neck graphic tee',              'puma', 'apparel',        'M',        70,   999.00, NULL,         0.00,  FALSE, FALSE), -- ₹300 off = 30% effective!
    ('8901000000029', 'Puma Evostripe Full-Zip Hoodie','Slim fit athletic hoodie with zippered pockets',         'puma', 'apparel',        'L',        17,  4299.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000030', 'Puma Active Woven Shorts',      'Quick-dry 7 inch workout shorts',                        'puma', 'sports-fitness', 'M',        42,  1699.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000031', 'Puma Phase Backpack II',        'Lightweight school and daily commuter backpack',         'puma', 'bags-luggage',   '22L',      35,  1499.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000032', 'Puma Challenger Duffel Medium', 'Durable gym duffel with side zip pocket',                'puma', 'bags-luggage',   '58L',      11,  2499.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000033', 'Puma Metal Cat Baseball Cap',   'Curved-visor adjustable cotton twill cap',               'puma', 'accessories',    'One Size', 48,   899.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000034', 'Puma Training Gloves',          'Padded half-finger weightlifting grip gloves',          'puma', 'sports-fitness', 'L',        19,  1199.00, NULL,         0.00,  FALSE, FALSE),

    -- -------------------- LEVIS (10 items; brand sale 15% OFF) --------------------
    ('8901000000035', 'Levis 501 Original Fit Jeans',  'Signature straight-leg button-fly denim jeans',          'levis', 'apparel',     '32', 26, 4599.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000036', 'Levis 511 Slim Fit Jeans',      'Modern slim stretch indigo denim jeans',                 'levis', 'apparel',     '30', 32, 3999.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000037', 'Levis 512 Slim Taper Jeans',    'Tailored slim taper dark wash jeans',                    'levis', 'apparel',     '34', 18, 4299.00, 'PERCENTAGE', 25.00, TRUE,  FALSE), -- Product 25% beats brand 15%
    ('8901000000038', 'Levis Trucker Denim Jacket',    'Heritage rigid cotton denim trucker jacket',             'levis', 'apparel',     'L',  10, 6499.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000039', 'Levis Batwing Logo Tee',        'Classic soft cotton crewneck t-shirt',                   'levis', 'apparel',     'M',  60, 1299.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000040', 'Levis Oxford Button-Down Shirt','Smart-casual long sleeve cotton oxford shirt',           'levis', 'apparel',     'XL', 14, 2799.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000041', 'Levis Chino Utility Shorts',    'Relaxed knee-length cotton twill summer shorts',         'levis', 'apparel',     '32',  0, 2299.00, NULL,         0.00,  FALSE, FALSE), -- Out of stock
    ('8901000000042', 'Levis Genuine Leather Belt',    'Full-grain casual jeans belt with metal buckle',         'levis', 'accessories', '34', 29, 1799.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000043', 'Levis Vintage Bifold Wallet',   'RFID-safe brown leather bifold wallet',                  'levis', 'accessories', 'One Size', 16, 1999.00, NULL,    0.00,  FALSE, FALSE),
    ('8901000000044', 'Levis Classic Canvas Tote',     'Heavyweight everyday carry cotton tote bag',             'levis', 'bags-luggage','One Size', 21, 1499.00, NULL,    0.00,  FALSE, FALSE),

    -- -------------------- ZARA (10 items; brand sale 10% OFF) --------------------
    ('8901000000045', 'Zara Linen Blend Blazer',       'Tailored slim-fit breathable summer blazer',             'zara', 'apparel',      'L',        8,  7990.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000046', 'Zara Oversized Cotton Shirt',   'Crisp poplin relaxed-fit button-up shirt',               'zara', 'apparel',      'M',       25,  2990.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000047', 'Zara Pleated Wide Trousers',    'High-waist fluid formal wide-leg trousers',              'zara', 'apparel',      '32',      14,  3990.00, 'PERCENTAGE', 20.00, TRUE,  FALSE),
    ('8901000000048', 'Zara Ribbed Knit Sweater',      'Soft lightweight crewneck transitional knit',            'zara', 'apparel',      'S',       19,  3290.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000049', 'Zara Satin Slip Midi Dress',    'Minimalist draped evening midi dress',                   'zara', 'apparel',      'S',        4,  4990.00, NULL,         0.00,  FALSE, FALSE), -- Low stock
    ('8901000000050', 'Zara Faux Leather Chelsea Boot','Slip-on ankle boot with elastic side gussets',           'zara', 'footwear',     'UK 8',    12,  5590.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000051', 'Zara Minimalist Crossbody Bag', 'Compact structured faux-leather shoulder bag',           'zara', 'bags-luggage', 'One Size',20,  2790.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000052', 'Zara Tortoise Sunglasses',      'UV400 polarized acetate frame sunglasses',               'zara', 'accessories',  'One Size',31,  1990.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000053', 'Zara Seoul Eau de Toilette',    'Fresh woody everyday fragrance 90ml',                    'zara', 'beauty-grooming','90ml',   23,  1690.00, NULL,         0.00,  FALSE, TRUE),  -- Excluded from brand sale
    ('8901000000054', 'Zara Red Vanilla Perfume',      'Warm floral and vanilla evening scent 90ml',             'zara', 'beauty-grooming','90ml',   18,  1690.00, NULL,         0.00,  FALSE, FALSE),

    -- -------------------- UNIQLO (9 items; no brand sale) --------------------
    ('8901000000055', 'Uniqlo AIRism Cotton Oversized','Smooth cool-touch heavyweight crewneck tee',             'uniqlo', 'apparel',     'M',       64,  1490.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000056', 'Uniqlo Ultra Light Down Jacket','Packable warm insulated travel puffer jacket',           'uniqlo', 'apparel',     'L',       13,  5990.00, 'FIXED',      700.00, TRUE,  FALSE),
    ('8901000000057', 'Uniqlo Supima Cotton Crew Tee', 'Extra-long staple soft Supima cotton basic tee',         'uniqlo', 'apparel',     'S',       80,   990.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000058', 'Uniqlo HEATTECH Thermal Top',   'Moisture-wicking heat-retaining innerwear crew',         'uniqlo', 'apparel',     'M',       36,  1490.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000059', 'Uniqlo Smart Ankle Pants',      'Two-way stretch wrinkle-resistant office trousers',      'uniqlo', 'apparel',     '32',      22,  2990.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000060', 'Uniqlo Linen Mandarin Shirt',   '100% European flax linen casual summer shirt',           'uniqlo', 'apparel',     'L',       17,  2490.00, 'PERCENTAGE', 10.00, TRUE,  FALSE),
    ('8901000000061', 'Uniqlo Round Mini Shoulder Bag','Viral water-repellent crescent crossbody bag',           'uniqlo', 'bags-luggage','One Size',52,  1490.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000062', 'Uniqlo UV Protection BucketHat','Lightweight foldable sun hat with UPF 50+',              'uniqlo', 'accessories', 'One Size',29,  1290.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000063', 'Uniqlo Merino Wool Cardigan',   'Fine gauge breathable merino layering cardigan',         'uniqlo', 'apparel',     'XL',       3,  3490.00, NULL,         0.00,  FALSE, FALSE), -- Low stock

    -- -------------------- BOAT (10 items; brand sale 25% OFF) --------------------
    ('8901000000064', 'boAt Airdopes 141 TWS',         '42H playtime ENx noise-cancelling wireless earbuds',     'boat', 'electronics',       'One Size', 75,  1499.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000065', 'boAt Rockerz 450 Pro',          'Over-ear Bluetooth headphones with 70H battery',         'boat', 'electronics',       'One Size', 44,  1999.00, 'PERCENTAGE', 15.00,  TRUE,  FALSE), -- Brand 25% beats product 15%
    ('8901000000066', 'boAt Stone 1200 Speaker',       '14W portable IPX7 waterproof RGB Bluetooth speaker',     'boat', 'electronics',       'One Size', 21,  3499.00, 'PERCENTAGE', 35.00,  TRUE,  FALSE), -- Product 35% beats brand 25%
    ('8901000000067', 'boAt Nirvana Ion ANC',          'Active noise cancellation dual EQ TWS earbuds',          'boat', 'electronics',       'One Size', 18,  2799.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000068', 'boAt Aavante Bar 1550',         '160W 2.1 channel soundbar with wired subwoofer',         'boat', 'electronics',       '160W',      6,  7999.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000069', 'boAt Wave Call 2 Smartwatch',   '1.83 inch HD display Bluetooth calling smartwatch',      'boat', 'watches-wearables', '46mm',     34,  1999.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000070', 'boAt Lunar Connect Ace',        'AMOLED round dial smartwatch with 100+ sports modes',    'boat', 'watches-wearables', '44mm',     12,  2999.00, NULL,         0.00,   FALSE, TRUE),  -- Excluded from brand sale
    ('8901000000071', 'boAt EnergyShroom PB300',       '10000mAh 22.5W fast-charging slim power bank',           'boat', 'electronics',       '10000mAh', 58,  1199.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000072', 'boAt BassHeads 100 Wired',      'Tangle-free hawk-inspired in-ear wired earphones',       'boat', 'electronics',       '3.5mm',   120,   399.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000073', 'boAt Type-C Braided Cable',     '1.5m fast-charge durable nylon braided USB-C cable',     'boat', 'accessories',       '1.5m',      0,   299.00, NULL,         0.00,   FALSE, FALSE), -- Out of stock

    -- -------------------- SONY (9 items; no brand sale) --------------------
    ('8901000000074', 'Sony WH-1000XM5 Headphones',    'Industry-leading wireless noise cancelling headphones',  'sony', 'electronics',       'One Size', 11, 29990.00, 'PERCENTAGE', 10.00,  TRUE,  FALSE),
    ('8901000000075', 'Sony WF-1000XM5 Earbuds',       'Compact flagship ANC true wireless earbuds',             'sony', 'electronics',       'One Size',  7, 21990.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000076', 'Sony WH-CH520 Wireless',        '50H battery lightweight on-ear Bluetooth headphones',    'sony', 'electronics',       'One Size', 28,  4490.00, 'FIXED',      500.00, TRUE,  FALSE),
    ('8901000000077', 'Sony SRS-XB100 Speaker',        'Pocket-sized durable IP67 waterproof mini speaker',      'sony', 'electronics',       'One Size', 23,  3990.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000078', 'Sony ULT Field 1 Speaker',      'Bass-boosted rugged portable wireless speaker',          'sony', 'electronics',       'One Size',  5,  8990.00, NULL,         0.00,   FALSE, FALSE), -- Low stock
    ('8901000000079', 'Sony Alpha ZV-E10 Camera',      'APS-C mirrorless vlogging camera with 16-50mm lens',     'sony', 'electronics',       'Kit',       2, 61990.00, 'FIXED',      3000.00,TRUE,  FALSE), -- Low stock
    ('8901000000080', 'Sony MDR-ZX110AP Wired',        'Foldable on-ear stereo headphones with inline mic',      'sony', 'electronics',       'One Size', 41,  1390.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000081', 'Sony DualSense Controller',     'PS5 wireless controller with haptic feedback',           'sony', 'electronics',       'One Size', 14,  5990.00, NULL,         0.00,   FALSE, FALSE),
    ('8901000000082', 'Sony Tough 64GB SD Card',       'UHS-II ultra-fast waterproof camera memory card',        'sony', 'accessories',       '64GB',     19,  3490.00, NULL,         0.00,   FALSE, FALSE),

    -- -------------------- FOSSIL (9 items; no brand sale) --------------------
    ('8901000000083', 'Fossil Grant Chronograph',      'Roman numeral stainless steel & leather dress watch',    'fossil', 'watches-wearables', '44mm',     12, 11495.00, 'PERCENTAGE', 15.00, TRUE,  FALSE),
    ('8901000000084', 'Fossil Neutra Minimalist',      'Clean analog watch with tan leather strap',              'fossil', 'watches-wearables', '42mm',      9,  9995.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000085', 'Fossil Gen 6 Smartwatch',       'Wear OS stainless steel touchscreen smartwatch',         'fossil', 'watches-wearables', '44mm',      4, 21995.00, 'FIXED',      2500.00,TRUE, FALSE), -- Low stock
    ('8901000000086', 'Fossil Townsman Automatic',     'Skeleton dial self-winding mechanical leather watch',    'fossil', 'watches-wearables', '44mm',      6, 17495.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000087', 'Fossil Carlie Mini Women',      'Rose-gold mesh strap petite analog wristwatch',          'fossil', 'watches-wearables', '28mm',     15,  9495.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000088', 'Fossil Buckner Messenger Bag',  'Full-grain leather padded 15-inch laptop messenger',     'fossil', 'bags-luggage',      '15 inch',   7, 16995.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000089', 'Fossil Derrick Leather Wallet', 'Dark brown bifold wallet with flip ID window',           'fossil', 'accessories',       'One Size', 26,  3495.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000090', 'Fossil Beaded Lava Bracelet',   'Adjustable semi-precious bead men bracelet',             'fossil', 'accessories',       'One Size', 33,  2495.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000091', 'Fossil Leather Card Case',      'Slim pocket cardholder crafted in soft leather',         'fossil', 'accessories',       'One Size',  0,  2195.00, NULL,         0.00,  FALSE, FALSE), -- Out of stock

    -- -------------------- NIVEA (9 items; no brand sale) --------------------
    ('8901000000092', 'Nivea Soft Light Moisturizer',  'Refreshing vitamin E and jojoba oil face & body cream',  'nivea', 'beauty-grooming', '300ml', 95,  449.00, 'PERCENTAGE', 10.00, TRUE,  FALSE),
    ('8901000000093', 'Nivea Cocoa Nourish Lotion',    '48H deep moisture body lotion for dry skin',             'nivea', 'beauty-grooming', '400ml', 72,  499.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000094', 'Nivea Men Deep Impact Wash',    'Black carbon purifying face wash for oily skin',         'nivea', 'beauty-grooming', '100ml', 84,  299.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000095', 'Nivea Sun Protect SPF 50+',     'Water-resistant lightweight moisturizing sunscreen',     'nivea', 'beauty-grooming', '125ml', 40,  599.00, 'FIXED',       75.00, TRUE,  FALSE),
    ('8901000000096', 'Nivea Fresh Active Deodorant',  '48H ocean-extract cooling deodorant spray',              'nivea', 'beauty-grooming', '150ml', 67,  325.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000097', 'Nivea Milk Delights Face Wash', 'Gentle saffron cleanser for normal to dry skin',         'nivea', 'beauty-grooming', '100ml', 53,  349.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000098', 'Nivea Men Shaving Gel Cool',    'Sensitive cooling shave gel with chamomile extract',     'nivea', 'beauty-grooming', '200ml', 31,  399.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000099', 'Nivea Cherry Shine Lip Balm',   '24H hydrating tinted lip balm with shimmer pigments',    'nivea', 'beauty-grooming', '4.8g',  88,  299.00, NULL,         0.00,  FALSE, FALSE),
    ('8901000000100', 'Nivea Creme Classic Blue Tin',  'Intensive all-purpose protective family moisturizer',    'nivea', 'beauty-grooming', '400ml', 46,  475.00, NULL,         0.00,  FALSE, FALSE)
)
INSERT INTO products (
    barcode, name, description, brand_id, category_id, size, stock_qty, price,
    discount_type, discount_value, discount_is_active, exclude_brand_discount, is_active
)
SELECT
    r.barcode,
    r.name,
    r.description,
    b.id,
    c.id,
    r.size,
    r.stock_qty,
    r.price,
    r.discount_type,
    r.discount_value,
    r.discount_is_active,
    r.exclude_brand_discount,
    TRUE
FROM raw_products r
JOIN brands b     ON b.slug = r.brand_slug
JOIN categories c ON c.slug = r.category_slug
ON CONFLICT (barcode) DO NOTHING;

COMMIT;

-- ============================================================================
-- VERIFICATION QUERIES (confirm exact counts & dynamic discount precedence)
-- ============================================================================
SELECT
    (SELECT COUNT(*) FROM brands)     AS total_brands,
    (SELECT COUNT(*) FROM categories) AS total_categories,
    (SELECT COUNT(*) FROM products)   AS total_products;

SELECT discount_source, COUNT(*) AS items
FROM v_catalog_products
GROUP BY discount_source
ORDER BY discount_source;

SELECT stock_status, COUNT(*) AS items
FROM v_catalog_products
GROUP BY stock_status
ORDER BY stock_status;
