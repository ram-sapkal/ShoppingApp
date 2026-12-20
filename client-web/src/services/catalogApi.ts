import { request, tokenStore } from './apiClient';
import type {
  Brand,
  CatalogQuery,
  Category,
  FilterFacets,
  PageResponse,
  Product,
  TokenResponse,
  UserProfile,
} from '../types/api';

export const catalogApi = {
  async login(email: string, password: string): Promise<UserProfile> {
    const data = await request<TokenResponse>('POST', '/api/v1/auth/login', {
      body: { email: email.trim(), password },
      auth: false,
    });
    tokenStore.save(data.accessToken, data.refreshToken);
    return data.user;
  },

  async registerClient(fullName: string, email: string, password: string): Promise<UserProfile> {
    const data = await request<TokenResponse>('POST', '/api/v1/auth/register', {
      body: { fullName: fullName.trim(), email: email.trim(), password },
      auth: false,
    });
    tokenStore.save(data.accessToken, data.refreshToken);
    return data.user;
  },

  async restoreSession(): Promise<UserProfile | null> {
    if (!tokenStore.getAccess()) return null;
    try {
      return await request<UserProfile>('GET', '/api/v1/auth/me');
    } catch {
      tokenStore.clear();
      return null;
    }
  },

  async logout(): Promise<void> {
    const refreshToken = tokenStore.getRefresh();
    try {
      await request('POST', '/api/v1/auth/logout', {
        body: refreshToken ? { refreshToken } : {},
      });
    } catch {
      // Clear local session regardless of network failure
    } finally {
      tokenStore.clear();
    }
  },

  getProducts(q: CatalogQuery): Promise<PageResponse<Product>> {
    return request<PageResponse<Product>>('GET', '/api/v1/catalog/products', {
      query: {
        q: q.q,
        brand_id: q.brandIds?.length ? q.brandIds.join(',') : undefined,
        category_id: q.categoryId,
        size: q.sizes?.length ? q.sizes.join(',') : undefined,
        min_price: q.minPrice,
        max_price: q.maxPrice,
        in_stock: q.inStock ? 'true' : undefined,
        on_sale: q.onSale ? 'true' : undefined,
        sort: q.sort || 'newest',
        include_thumbnails: 'true',
        page: q.page || 1,
        limit: q.limit || 16,
      },
    });
  },

  getProductDetail(id: string): Promise<Product> {
    return request<Product>('GET', `/api/v1/catalog/products/${encodeURIComponent(id)}`);
  },

  lookupBarcode(barcode: string): Promise<Product> {
    return request<Product>('GET', `/api/v1/catalog/products/barcode/${encodeURIComponent(barcode.trim())}`);
  },

  getFilters(): Promise<FilterFacets> {
    return request<FilterFacets>('GET', '/api/v1/catalog/filters');
  },

  getBrands(): Promise<Brand[]> {
    return request<Brand[]>('GET', '/api/v1/catalog/brands');
  },

  getCategories(): Promise<Category[]> {
    return request<Category[]>('GET', '/api/v1/catalog/categories');
  },
};

export function formatINR(amount: number): string {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: amount % 1 === 0 ? 0 : 2,
  }).format(amount);
}

export function toDataUri(mimeType?: string | null, base64?: string | null): string | null {
  if (!base64) return null;
  if (base64.startsWith('data:')) return base64;
  return `data:${mimeType || 'image/jpeg'};base64,${base64}`;
}
