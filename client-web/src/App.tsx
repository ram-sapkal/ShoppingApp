import { useCallback, useEffect, useMemo, useState, FormEvent } from 'react';
import {
  Search,
  ScanBarcode,
  LogOut,
  SlidersHorizontal,
  X,
  Tag,
  ShieldCheck,
  ChevronLeft,
  ChevronRight,
  RotateCcw,
  User as UserIcon,
} from 'lucide-react';
import { catalogApi, formatINR } from './services/catalogApi';
import { getCryptoInitError } from './services/apiClient';
import type { Brand, Category, FilterFacets, Product, UserProfile } from './types/api';
import { AuthScreen } from './components/AuthScreen';
import { ProductVisual } from './components/ProductVisual';
import { ProductDetailModal } from './components/ProductDetailModal';
import { BarcodeLookupModal } from './components/BarcodeLookupModal';

const PAGE_SIZE = 16;

function formatDiscountBadge(brand: Brand): string {
  const { type, value } = brand.discount;
  if (!type || value <= 0) return '';
  return type === 'PERCENTAGE' ? `${value}% OFF` : `₹${value} OFF`;
}

export function App() {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [restoring, setRestoring] = useState(true);
  const configError = useMemo(() => getCryptoInitError(), []);

  // Facets
  const [facets, setFacets] = useState<FilterFacets | null>(null);
  const [brands, setBrands] = useState<Brand[]>([]);
  const [categories, setCategories] = useState<Category[]>([]);

  // Filters
  const [searchInput, setSearchInput] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedBrandIds, setSelectedBrandIds] = useState<string[]>([]);
  const [selectedCategoryId, setSelectedCategoryId] = useState<string | undefined>();
  const [selectedSizes, setSelectedSizes] = useState<string[]>([]);
  const [minPrice, setMinPrice] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const [onSaleOnly, setOnSaleOnly] = useState(false);
  const [inStockOnly, setInStockOnly] = useState(false);
  const [sort, setSort] = useState('newest');
  const [page, setPage] = useState(1);

  // Catalog state
  const [products, setProducts] = useState<Product[]>([]);
  const [totalItems, setTotalItems] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // UI overlays
  const [mobileFiltersOpen, setMobileFiltersOpen] = useState(false);
  const [barcodeOpen, setBarcodeOpen] = useState(false);
  const [selectedProductId, setSelectedProductId] = useState<string | null>(null);

  useEffect(() => {
    if (configError) {
      setRestoring(false);
      return;
    }
    catalogApi
      .restoreSession()
      .then((u) => setUser(u))
      .finally(() => setRestoring(false));
  }, [configError]);

  useEffect(() => {
    if (!user) return;
    catalogApi
      .getFilters()
      .then((f) => {
        setFacets(f);
        setBrands(f.brands);
        setCategories(f.categories);
      })
      .catch(() => {
        // Fallback if filters call fails
      });
  }, [user]);

  const loadProducts = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    setError(null);
    try {
      const res = await catalogApi.getProducts({
        q: searchQuery || undefined,
        brandIds: selectedBrandIds,
        categoryId: selectedCategoryId,
        sizes: selectedSizes,
        minPrice: minPrice || undefined,
        maxPrice: maxPrice || undefined,
        onSale: onSaleOnly,
        inStock: inStockOnly,
        sort,
        page,
        limit: PAGE_SIZE,
      });
      setProducts(res.data);
      setTotalItems(res.pagination.totalItems);
      setTotalPages(Math.max(1, res.pagination.totalPages));
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load catalog.');
    } finally {
      setLoading(false);
    }
  }, [
    user,
    searchQuery,
    selectedBrandIds,
    selectedCategoryId,
    selectedSizes,
    minPrice,
    maxPrice,
    onSaleOnly,
    inStockOnly,
    sort,
    page,
  ]);

  useEffect(() => {
    void loadProducts();
  }, [loadProducts]);

  const activeSaleBrands = useMemo(
    () => brands.filter((b) => b.discount.currentlyEffective),
    [brands],
  );

  const hasActiveFilters =
    Boolean(searchQuery) ||
    selectedBrandIds.length > 0 ||
    Boolean(selectedCategoryId) ||
    selectedSizes.length > 0 ||
    Boolean(minPrice) ||
    Boolean(maxPrice) ||
    onSaleOnly ||
    inStockOnly;

  function clearAllFilters() {
    setSearchInput('');
    setSearchQuery('');
    setSelectedBrandIds([]);
    setSelectedCategoryId(undefined);
    setSelectedSizes([]);
    setMinPrice('');
    setMaxPrice('');
    setOnSaleOnly(false);
    setInStockOnly(false);
    setSort('newest');
    setPage(1);
  }

  function toggleBrand(brandId: string) {
    setPage(1);
    setSelectedBrandIds((prev) =>
      prev.includes(brandId) ? prev.filter((id) => id !== brandId) : [...prev, brandId],
    );
  }

  function selectOnlySaleBrand(brandId: string) {
    setPage(1);
    setSelectedBrandIds([brandId]);
    setSelectedCategoryId(undefined);
    setOnSaleOnly(false);
  }

  function toggleSize(size: string) {
    setPage(1);
    setSelectedSizes((prev) =>
      prev.includes(size) ? prev.filter((s) => s !== size) : [...prev, size],
    );
  }

  function handleSearchSubmit(e: FormEvent) {
    e.preventDefault();
    setPage(1);
    setSearchQuery(searchInput.trim());
  }

  async function handleLogout() {
    await catalogApi.logout();
    setUser(null);
    clearAllFilters();
  }

  if (restoring) {
    return (
      <div className="boot-screen">
        <div className="spinner" />
        <p>Initializing encrypted storefront...</p>
      </div>
    );
  }

  if (!user) {
    return <AuthScreen onAuthenticated={setUser} configError={configError} />;
  }

  const filterContent = (
    <div className="filter-sections">
      <div className="filter-head">
        <span>Filters</span>
        {hasActiveFilters && (
          <button type="button" className="link-btn" onClick={clearAllFilters}>
            <RotateCcw size={13} /> Clear all
          </button>
        )}
      </div>

      <div className="filter-group">
        <h4>Availability & Deals</h4>
        <label className="toggle-row">
          <input
            type="checkbox"
            checked={onSaleOnly}
            onChange={(e) => {
              setPage(1);
              setOnSaleOnly(e.target.checked);
            }}
          />
          <span>On Sale Only</span>
        </label>
        <label className="toggle-row">
          <input
            type="checkbox"
            checked={inStockOnly}
            onChange={(e) => {
              setPage(1);
              setInStockOnly(e.target.checked);
            }}
          />
          <span>In Stock Only</span>
        </label>
      </div>

      <div className="filter-group">
        <h4>Categories</h4>
        <div className="filter-list">
          <button
            type="button"
            className={`filter-list-btn ${!selectedCategoryId ? 'active' : ''}`}
            onClick={() => {
              setPage(1);
              setSelectedCategoryId(undefined);
            }}
          >
            <span>All Categories</span>
            <span className="count">{brands.reduce((s, b) => s + b.productCount, 0)}</span>
          </button>
          {categories.map((cat) => (
            <button
              type="button"
              key={cat.id}
              className={`filter-list-btn ${selectedCategoryId === cat.id ? 'active' : ''}`}
              onClick={() => {
                setPage(1);
                setSelectedCategoryId(selectedCategoryId === cat.id ? undefined : cat.id);
              }}
            >
              <span>{cat.name}</span>
              <span className="count">{cat.productCount}</span>
            </button>
          ))}
        </div>
      </div>

      <div className="filter-group">
        <h4>Brands</h4>
        <div className="filter-list">
          {brands.map((b) => {
            const checked = selectedBrandIds.includes(b.id);
            const badge = b.discount.currentlyEffective ? formatDiscountBadge(b) : '';
            return (
              <label key={b.id} className="toggle-row brand-row">
                <input type="checkbox" checked={checked} onChange={() => toggleBrand(b.id)} />
                <span className="brand-name-col">
                  {b.name}
                  {badge && <em className="mini-sale-badge">{badge}</em>}
                </span>
                <span className="count">{b.productCount}</span>
              </label>
            );
          })}
        </div>
      </div>

      {facets && facets.sizes.length > 0 && (
        <div className="filter-group">
          <h4>Size</h4>
          <div className="size-grid">
            {facets.sizes.slice(0, 24).map((sz) => (
              <button
                type="button"
                key={sz}
                className={`size-chip ${selectedSizes.includes(sz) ? 'active' : ''}`}
                onClick={() => toggleSize(sz)}
              >
                {sz}
              </button>
            ))}
          </div>
        </div>
      )}

      <div className="filter-group">
        <h4>Price Range (₹)</h4>
        <div className="price-inputs">
          <input
            type="number"
            min="0"
            placeholder="Min"
            value={minPrice}
            onChange={(e) => {
              setPage(1);
              setMinPrice(e.target.value);
            }}
          />
          <span>—</span>
          <input
            type="number"
            min="0"
            placeholder="Max"
            value={maxPrice}
            onChange={(e) => {
              setPage(1);
              setMaxPrice(e.target.value);
            }}
          />
        </div>
      </div>
    </div>
  );

  return (
    <div className="store-shell">
      {/* Top Promo Ticker */}
      {activeSaleBrands.length > 0 && (
        <div className="promo-bar">
          <div className="promo-inner">
            <span className="promo-label">
              <Tag size={13} /> LIVE BRAND SALES:
            </span>
            <div className="promo-links">
              {activeSaleBrands.map((b) => (
                <button
                  type="button"
                  key={b.id}
                  className="promo-chip"
                  onClick={() => selectOnlySaleBrand(b.id)}
                >
                  {b.name} <strong>{formatDiscountBadge(b)}</strong>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Main Sticky Header */}
      <header className="site-header">
        <div className="header-inner">
          <button type="button" className="header-brand" onClick={clearAllFilters}>
            <span className="logo-mark">
              <ScanBarcode size={20} />
            </span>
            <span className="brand-wordmark">Barcode Shop</span>
          </button>

          <form onSubmit={handleSearchSubmit} className="header-search">
            <Search size={18} />
            <input
              type="text"
              placeholder="Search products, brands, or barcode..."
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
            />
            {searchInput && (
              <button
                type="button"
                className="icon-btn"
                aria-label="Clear search"
                onClick={() => {
                  setSearchInput('');
                  setSearchQuery('');
                  setPage(1);
                }}
              >
                <X size={16} />
              </button>
            )}
          </form>

          <div className="header-actions">
            <button
              type="button"
              className="btn-secondary"
              onClick={() => setBarcodeOpen(true)}
            >
              <ScanBarcode size={17} />
              <span className="hide-sm">Scan Barcode</span>
            </button>

            <div className="user-pill" title={`${user.email} (${user.role})`}>
              <UserIcon size={15} />
              <span className="hide-sm">{user.fullName.split(' ')[0]}</span>
              <span className={`role-dot ${user.role === 'ADMIN' ? 'role-admin' : ''}`}>
                {user.role}
              </span>
            </div>

            <button
              type="button"
              className="icon-btn logout-btn"
              onClick={() => void handleLogout()}
              title="Sign Out"
              aria-label="Sign Out"
            >
              <LogOut size={18} />
            </button>
          </div>
        </div>
      </header>

      {/* Main Content */}
      <main className="store-main">
        {/* Compact Hero Banner */}
        <section className="store-hero">
          <div className="store-hero-copy">
            <span className="hero-kicker">
              <ShieldCheck size={14} /> Verified AES-256-GCM Catalog
            </span>
            <h1>Shop Smarter. Save More Automatically.</h1>
            <p>
              Best-discount engine compares brand-wide promotions and product deals in real time so
              you always see the lowest final price.
            </p>
            <div className="hero-cta-row">
              <button
                type="button"
                className="btn-primary"
                onClick={() => {
                  setPage(1);
                  setOnSaleOnly(true);
                }}
              >
                Shop All Deals
              </button>
              <button
                type="button"
                className="btn-ghost-light"
                onClick={() => setBarcodeOpen(true)}
              >
                <ScanBarcode size={16} /> Lookup by Barcode
              </button>
            </div>
          </div>
        </section>

        <div className="catalog-layout">
          {/* Desktop Sidebar */}
          <aside className="filter-sidebar">{filterContent}</aside>

          {/* Product Column */}
          <section className="catalog-content">
            <div className="catalog-toolbar">
              <div className="toolbar-left">
                <button
                  type="button"
                  className="btn-secondary mobile-filter-btn"
                  onClick={() => setMobileFiltersOpen(true)}
                >
                  <SlidersHorizontal size={16} /> Filters
                </button>
                <span className="result-count">
                  Showing <strong>{products.length}</strong> of <strong>{totalItems}</strong> items
                </span>
              </div>

              <div className="toolbar-right">
                <label className="sort-select">
                  <span>Sort</span>
                  <select
                    value={sort}
                    onChange={(e) => {
                      setPage(1);
                      setSort(e.target.value);
                    }}
                  >
                    <option value="newest">Newest Arrivals</option>
                    <option value="price_asc">Price: Low to High</option>
                    <option value="price_desc">Price: High to Low</option>
                    <option value="discount_desc">Biggest Discount</option>
                    <option value="name_asc">Name: A to Z</option>
                  </select>
                </label>
              </div>
            </div>

            {error && <div className="alert-error">{error}</div>}

            {loading ? (
              <div className="product-grid">
                {Array.from({ length: 8 }).map((_, i) => (
                  <div key={i} className="product-card skeleton-card">
                    <div className="skeleton-media" />
                    <div className="skeleton-lines">
                      <span />
                      <span />
                      <span />
                    </div>
                  </div>
                ))}
              </div>
            ) : products.length === 0 ? (
              <div className="empty-state">
                <Search size={36} />
                <h3>No matching products</h3>
                <p>Try clearing some filters or searching for another brand or barcode.</p>
                <button type="button" className="btn-primary" onClick={clearAllFilters}>
                  Reset Filters
                </button>
              </div>
            ) : (
              <div className="product-grid">
                {products.map((p) => {
                  const hasDiscount = p.pricing.effectiveDiscountAmount > 0;
                  return (
                    <article
                      key={p.id}
                      className="product-card"
                      onClick={() => setSelectedProductId(p.id)}
                      role="button"
                      tabIndex={0}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' || e.key === ' ') setSelectedProductId(p.id);
                      }}
                    >
                      <div className="card-media">
                        <ProductVisual
                          name={p.name}
                          brandName={p.brand.name}
                          categoryName={p.category.name}
                          mimeType={p.primaryImage?.mimeType}
                          base64={p.primaryImage?.thumbnailBase64}
                        />
                        {hasDiscount && (
                          <span
                            className={`discount-ribbon ${
                              p.pricing.discountSource === 'BRAND' ? 'ribbon-brand' : 'ribbon-product'
                            }`}
                          >
                            {p.pricing.effectiveDiscountPercent.toFixed(0)}% OFF
                            {p.pricing.discountSource === 'BRAND' ? ' • Brand' : ''}
                          </span>
                        )}
                        {p.stockStatus === 'OUT_OF_STOCK' && (
                          <span className="out-overlay">Out of Stock</span>
                        )}
                      </div>

                      <div className="card-body">
                        <div className="card-top-meta">
                          <span className="brand-eyebrow">{p.brand.name}</span>
                          {p.size && <span className="size-tag">{p.size}</span>}
                        </div>
                        <h3 className="card-title">{p.name}</h3>
                        <p className="card-category">{p.category.name}</p>

                        <div className="card-price-row">
                          <span className="price-final">{formatINR(p.pricing.finalPrice)}</span>
                          {hasDiscount && (
                            <span className="price-mrp">{formatINR(p.pricing.originalPrice)}</span>
                          )}
                        </div>

                        <div className="card-footer">
                          <span
                            className={`stock-indicator ${
                              p.stockStatus === 'OUT_OF_STOCK'
                                ? 'is-out'
                                : p.stockStatus === 'LOW_STOCK'
                                  ? 'is-low'
                                  : 'is-in'
                            }`}
                          >
                            {p.stockStatus === 'OUT_OF_STOCK'
                              ? 'Out of stock'
                              : p.stockStatus === 'LOW_STOCK'
                                ? `Only ${p.stockQty} left`
                                : 'In stock'}
                          </span>
                          <span className="card-barcode">{p.barcode.slice(-6)}</span>
                        </div>
                      </div>
                    </article>
                  );
                })}
              </div>
            )}

            {/* Pagination */}
            {totalPages > 1 && (
              <nav className="pagination" aria-label="Pagination">
                <button
                  type="button"
                  className="btn-secondary"
                  disabled={page <= 1 || loading}
                  onClick={() => {
                    setPage((p) => Math.max(1, p - 1));
                    window.scrollTo({ top: 0, behavior: 'smooth' });
                  }}
                >
                  <ChevronLeft size={16} /> Prev
                </button>
                <span className="page-indicator">
                  Page <strong>{page}</strong> of <strong>{totalPages}</strong>
                </span>
                <button
                  type="button"
                  className="btn-secondary"
                  disabled={page >= totalPages || loading}
                  onClick={() => {
                    setPage((p) => Math.min(totalPages, p + 1));
                    window.scrollTo({ top: 0, behavior: 'smooth' });
                  }}
                >
                  Next <ChevronRight size={16} />
                </button>
              </nav>
            )}
          </section>
        </div>
      </main>

      {/* Mobile Filter Drawer */}
      {mobileFiltersOpen && (
        <div className="drawer-backdrop" onClick={() => setMobileFiltersOpen(false)}>
          <div className="drawer-panel" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-header">
              <strong>Filter Catalog</strong>
              <button type="button" className="icon-btn" onClick={() => setMobileFiltersOpen(false)}>
                <X size={20} />
              </button>
            </div>
            <div className="drawer-body">{filterContent}</div>
            <button
              type="button"
              className="btn-primary btn-full"
              onClick={() => setMobileFiltersOpen(false)}
            >
              Show {totalItems} Results
            </button>
          </div>
        </div>
      )}

      <ProductDetailModal productId={selectedProductId} onClose={() => setSelectedProductId(null)} />

      <BarcodeLookupModal
        open={barcodeOpen}
        onClose={() => setBarcodeOpen(false)}
        onProductFound={(product) => {
          setBarcodeOpen(false);
          setSelectedProductId(product.id);
        }}
      />
    </div>
  );
}
export default App;
