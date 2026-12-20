import { useEffect, useState } from 'react';
import { X, Copy, Check, Tag, Package, Barcode, Sparkles } from 'lucide-react';
import { catalogApi, formatINR } from '../services/catalogApi';
import type { Product } from '../types/api';
import { ProductVisual } from './ProductVisual';

interface ProductDetailModalProps {
  productId: string | null;
  onClose: () => void;
}

export function ProductDetailModal({ productId, onClose }: ProductDetailModalProps) {
  const [product, setProduct] = useState<Product | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [activeImgIdx, setActiveImgIdx] = useState(0);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (!productId) {
      setProduct(null);
      return;
    }
    let cancelled = false;
    setLoading(true);
    setError(null);
    setActiveImgIdx(0);
    catalogApi
      .getProductDetail(productId)
      .then((res) => {
        if (!cancelled) setProduct(res);
      })
      .catch((err) => {
        if (!cancelled) setError(err instanceof Error ? err.message : 'Unable to load product.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [productId]);

  useEffect(() => {
    if (!productId) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [productId, onClose]);

  if (!productId) return null;

  function copyBarcode() {
    if (!product) return;
    navigator.clipboard?.writeText(product.barcode);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  }

  const images = product?.images ?? [];
  const activeImg = images[activeImgIdx] ?? null;

  return (
    <div className="modal-backdrop" onClick={onClose} role="dialog" aria-modal="true">
      <div className="modal-card modal-wide" onClick={(e) => e.stopPropagation()}>
        <button type="button" className="modal-close" onClick={onClose} aria-label="Close">
          <X size={20} />
        </button>

        {loading && (
          <div className="modal-state">
            <div className="spinner" />
            <p>Decrypting product details...</p>
          </div>
        )}

        {error && (
          <div className="modal-state">
            <div className="alert-error">{error}</div>
          </div>
        )}

        {!loading && !error && product && (
          <div className="detail-grid">
            <div className="detail-media">
              <div className="detail-main-image">
                <ProductVisual
                  name={product.name}
                  brandName={product.brand.name}
                  categoryName={product.category.name}
                  mimeType={activeImg?.mimeType ?? product.primaryImage?.mimeType}
                  base64={
                    activeImg?.imageBase64 ??
                    activeImg?.thumbnailBase64 ??
                    product.primaryImage?.thumbnailBase64
                  }
                />
                {product.pricing.effectiveDiscountAmount > 0 && (
                  <span
                    className={`discount-ribbon ${
                      product.pricing.discountSource === 'BRAND' ? 'ribbon-brand' : 'ribbon-product'
                    }`}
                  >
                    {product.pricing.effectiveDiscountPercent.toFixed(0)}% OFF
                    {product.pricing.discountSource === 'BRAND' ? ' • Brand Sale' : ' • Deal'}
                  </span>
                )}
              </div>

              {images.length > 1 && (
                <div className="detail-thumbs">
                  {images.map((img, i) => (
                    <button
                      type="button"
                      key={img.id}
                      className={`thumb-btn ${i === activeImgIdx ? 'active' : ''}`}
                      onClick={() => setActiveImgIdx(i)}
                    >
                      <ProductVisual
                        name={product.name}
                        brandName={product.brand.name}
                        categoryName={product.category.name}
                        mimeType={img.mimeType}
                        base64={img.thumbnailBase64 ?? img.imageBase64}
                      />
                    </button>
                  ))}
                </div>
              )}
            </div>

            <div className="detail-info">
              <div className="detail-meta-row">
                <span className="brand-eyebrow">{product.brand.name}</span>
                <span className="dot">•</span>
                <span className="category-text">{product.category.name}</span>
              </div>

              <h2 className="detail-title">{product.name}</h2>

              <div className="detail-badges">
                {product.size && (
                  <span className="soft-pill">
                    <Package size={13} /> Size: {product.size}
                  </span>
                )}
                <button type="button" className="soft-pill barcode-pill" onClick={copyBarcode}>
                  <Barcode size={13} /> {product.barcode}
                  {copied ? <Check size={13} /> : <Copy size={13} />}
                </button>
                <span
                  className={`stock-pill ${
                    product.stockStatus === 'OUT_OF_STOCK'
                      ? 'stock-out'
                      : product.stockStatus === 'LOW_STOCK'
                        ? 'stock-low'
                        : 'stock-in'
                  }`}
                >
                  {product.stockStatus === 'OUT_OF_STOCK'
                    ? 'Out of stock'
                    : product.stockStatus === 'LOW_STOCK'
                      ? `Only ${product.stockQty} left`
                      : `In stock (${product.stockQty})`}
                </span>
              </div>

              <div className="pricing-box">
                <div className="pricing-headline">
                  <span className="price-final-lg">{formatINR(product.pricing.finalPrice)}</span>
                  {product.pricing.effectiveDiscountAmount > 0 && (
                    <>
                      <span className="price-mrp-lg">{formatINR(product.pricing.originalPrice)}</span>
                      <span className="save-pill">
                        <Sparkles size={13} /> Save {formatINR(product.pricing.effectiveDiscountAmount)}
                      </span>
                    </>
                  )}
                </div>

                {product.pricing.effectiveDiscountAmount > 0 && (
                  <div className="pricing-breakdown">
                    <div>
                      <span>Original MRP</span>
                      <span>{formatINR(product.pricing.originalPrice)}</span>
                    </div>
                    {product.pricing.productDiscountAmount > 0 && (
                      <div>
                        <span>Product Discount</span>
                        <span>-{formatINR(product.pricing.productDiscountAmount)}</span>
                      </div>
                    )}
                    {product.pricing.brandDiscountAmount > 0 && (
                      <div>
                        <span>Brand Sale ({product.brand.name})</span>
                        <span>-{formatINR(product.pricing.brandDiscountAmount)}</span>
                      </div>
                    )}
                    <div className="breakdown-applied">
                      <span>
                        <Tag size={13} /> Best Offer Applied
                      </span>
                      <strong>
                        {product.pricing.discountSource === 'BRAND' ? 'Brand Sale' : 'Product Discount'}
                      </strong>
                    </div>
                  </div>
                )}

                {product.excludeBrandDiscount && (
                  <p className="exclude-note">
                    Limited edition item — excluded from brand-wide promotional sales.
                  </p>
                )}
              </div>

              {product.description && (
                <div className="detail-description">
                  <h3>Product Details</h3>
                  <p>{product.description}</p>
                </div>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
