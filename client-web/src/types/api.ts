export type Role = 'ADMIN' | 'CLIENT';
export type DiscountType = 'PERCENTAGE' | 'FIXED';
export type DiscountSource = 'NONE' | 'PRODUCT' | 'BRAND';
export type StockStatus = 'IN_STOCK' | 'LOW_STOCK' | 'OUT_OF_STOCK';

export interface UserProfile {
  id: string;
  fullName: string;
  email: string;
  role: Role;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface DiscountInfo {
  type: DiscountType | null;
  value: number;
  active: boolean;
  currentlyEffective: boolean;
  startsAt?: string | null;
  endsAt?: string | null;
}

export interface Brand {
  id: string;
  name: string;
  slug: string;
  description?: string | null;
  active: boolean;
  discount: DiscountInfo;
  productCount: number;
}

export interface Category {
  id: string;
  name: string;
  slug: string;
  parentId?: string | null;
  active: boolean;
  productCount: number;
}

export interface NamedRef {
  id: string;
  name: string;
  slug: string;
}

export interface PricingSummary {
  originalPrice: number;
  productDiscountAmount: number;
  brandDiscountAmount: number;
  effectiveDiscountAmount: number;
  effectiveDiscountPercent: number;
  discountSource: DiscountSource;
  finalPrice: number;
}

export interface PrimaryImageSummary {
  id: string;
  mimeType: string;
  thumbnailBase64?: string | null;
}

export interface ProductImage {
  id: string;
  productId?: string;
  mimeType: string;
  fileSizeBytes: number;
  primary: boolean;
  sortOrder: number;
  altText?: string | null;
  imageBase64?: string | null;
  thumbnailBase64?: string | null;
}

export interface Product {
  id: string;
  barcode: string;
  name: string;
  description?: string | null;
  brand: NamedRef;
  category: NamedRef;
  size?: string | null;
  stockQty: number;
  stockStatus: StockStatus;
  excludeBrandDiscount: boolean;
  active: boolean;
  pricing: PricingSummary;
  primaryImage?: PrimaryImageSummary | null;
  images?: ProductImage[] | null;
  createdAt: string;
  updatedAt: string;
}

export interface PageResponse<T> {
  data: T[];
  pagination: {
    page: number;
    limit: number;
    totalItems: number;
    totalPages: number;
  };
}

export interface FilterFacets {
  sizes: string[];
  minPrice: number;
  maxPrice: number;
  brands: Brand[];
  categories: Category[];
}

export interface ApiErrorBody {
  error: {
    code: string;
    message: string;
    details?: Record<string, string> | null;
  };
}

export interface CatalogQuery {
  q?: string;
  brandIds?: string[];
  categoryId?: string;
  sizes?: string[];
  minPrice?: string;
  maxPrice?: string;
  inStock?: boolean;
  onSale?: boolean;
  sort?: string;
  page?: number;
  limit?: number;
}
