class UserProfile {
  const UserProfile({
    required this.id,
    required this.fullName,
    required this.email,
    required this.role,
  });

  final String id;
  final String fullName;
  final String email;
  final String role; // 'ADMIN' or 'CLIENT'

  bool get isAdmin => role == 'ADMIN';

  factory UserProfile.fromJson(Map<String, dynamic> json) => UserProfile(
        id: json['id'] as String,
        fullName: json['fullName'] as String,
        email: json['email'] as String,
        role: json['role'] as String,
      );
}

class DiscountInfo {
  const DiscountInfo({
    this.type,
    required this.value,
    required this.active,
    this.currentlyEffective = false,
    this.startsAt,
    this.endsAt,
  });

  final String? type; // 'PERCENTAGE' or 'FIXED'
  final double value;
  final bool active;
  final bool currentlyEffective;
  final String? startsAt;
  final String? endsAt;

  factory DiscountInfo.fromJson(Map<String, dynamic> json) => DiscountInfo(
        type: json['type'] as String?,
        value: _toDouble(json['value']),
        active: (json['active'] as bool?) ?? false,
        currentlyEffective: (json['currentlyEffective'] as bool?) ?? false,
        startsAt: json['startsAt'] as String?,
        endsAt: json['endsAt'] as String?,
      );

  String get badgeLabel {
    if (type == null || value <= 0) return '';
    final formatted = value % 1 == 0 ? value.toInt().toString() : value.toStringAsFixed(2);
    return type == 'PERCENTAGE' ? '$formatted% OFF' : '₹$formatted OFF';
  }
}

class BrandModel {
  const BrandModel({
    required this.id,
    required this.name,
    required this.slug,
    this.description,
    required this.active,
    required this.discount,
    required this.productCount,
  });

  final String id;
  final String name;
  final String slug;
  final String? description;
  final bool active;
  final DiscountInfo discount;
  final int productCount;

  factory BrandModel.fromJson(Map<String, dynamic> json) => BrandModel(
        id: json['id'] as String,
        name: json['name'] as String,
        slug: json['slug'] as String,
        description: json['description'] as String?,
        active: (json['active'] as bool?) ?? true,
        discount: json['discount'] is Map<String, dynamic>
            ? DiscountInfo.fromJson(json['discount'] as Map<String, dynamic>)
            : const DiscountInfo(value: 0, active: false),
        productCount: (json['productCount'] as num?)?.toInt() ?? 0,
      );
}

class BrandDiscountPreviewItem {
  const BrandDiscountPreviewItem({
    required this.productId,
    required this.barcode,
    required this.name,
    required this.originalPrice,
    required this.currentFinalPrice,
    required this.previewFinalPrice,
    required this.excludedFromBrandDiscount,
  });

  final String productId;
  final String barcode;
  final String name;
  final double originalPrice;
  final double currentFinalPrice;
  final double previewFinalPrice;
  final bool excludedFromBrandDiscount;

  factory BrandDiscountPreviewItem.fromJson(Map<String, dynamic> json) =>
      BrandDiscountPreviewItem(
        productId: json['productId'] as String,
        barcode: json['barcode'] as String,
        name: json['name'] as String,
        originalPrice: _toDouble(json['originalPrice']),
        currentFinalPrice: _toDouble(json['currentFinalPrice']),
        previewFinalPrice: _toDouble(json['previewFinalPrice']),
        excludedFromBrandDiscount: (json['excludedFromBrandDiscount'] as bool?) ?? false,
      );
}

class CategoryModel {
  const CategoryModel({
    required this.id,
    required this.name,
    required this.slug,
    this.parentId,
    required this.active,
    required this.productCount,
  });

  final String id;
  final String name;
  final String slug;
  final String? parentId;
  final bool active;
  final int productCount;

  factory CategoryModel.fromJson(Map<String, dynamic> json) => CategoryModel(
        id: json['id'] as String,
        name: json['name'] as String,
        slug: json['slug'] as String,
        parentId: json['parentId'] as String?,
        active: (json['active'] as bool?) ?? true,
        productCount: (json['productCount'] as num?)?.toInt() ?? 0,
      );
}

class NamedRef {
  const NamedRef({required this.id, required this.name, required this.slug});

  final String id;
  final String name;
  final String slug;

  factory NamedRef.fromJson(Map<String, dynamic> json) => NamedRef(
        id: json['id'] as String,
        name: json['name'] as String,
        slug: json['slug'] as String,
      );
}

class PricingSummary {
  const PricingSummary({
    required this.originalPrice,
    required this.productDiscountAmount,
    required this.brandDiscountAmount,
    required this.effectiveDiscountAmount,
    required this.effectiveDiscountPercent,
    required this.discountSource,
    required this.finalPrice,
  });

  final double originalPrice;
  final double productDiscountAmount;
  final double brandDiscountAmount;
  final double effectiveDiscountAmount;
  final double effectiveDiscountPercent;
  final String discountSource; // 'NONE', 'PRODUCT', 'BRAND'
  final double finalPrice;

  bool get hasDiscount => effectiveDiscountAmount > 0;

  factory PricingSummary.fromJson(Map<String, dynamic> json) => PricingSummary(
        originalPrice: _toDouble(json['originalPrice']),
        productDiscountAmount: _toDouble(json['productDiscountAmount']),
        brandDiscountAmount: _toDouble(json['brandDiscountAmount']),
        effectiveDiscountAmount: _toDouble(json['effectiveDiscountAmount']),
        effectiveDiscountPercent: _toDouble(json['effectiveDiscountPercent']),
        discountSource: (json['discountSource'] as String?) ?? 'NONE',
        finalPrice: _toDouble(json['finalPrice']),
      );
}

class ProductImageModel {
  const ProductImageModel({
    required this.id,
    this.productId,
    required this.mimeType,
    this.primary = false,
    this.sortOrder = 0,
    this.altText,
    this.imageBase64,
    this.thumbnailBase64,
  });

  final String id;
  final String? productId;
  final String mimeType;
  final bool primary;
  final int sortOrder;
  final String? altText;
  final String? imageBase64;
  final String? thumbnailBase64;

  factory ProductImageModel.fromJson(Map<String, dynamic> json) => ProductImageModel(
        id: json['id'] as String,
        productId: json['productId'] as String?,
        mimeType: (json['mimeType'] as String?) ?? 'image/png',
        primary: (json['primary'] as bool?) ?? false,
        sortOrder: (json['sortOrder'] as num?)?.toInt() ?? 0,
        altText: json['altText'] as String?,
        imageBase64: json['imageBase64'] as String?,
        thumbnailBase64: json['thumbnailBase64'] as String?,
      );
}

class ProductModel {
  const ProductModel({
    required this.id,
    required this.barcode,
    required this.name,
    this.description,
    required this.brand,
    required this.category,
    this.size,
    required this.stockQty,
    required this.stockStatus,
    required this.excludeBrandDiscount,
    required this.active,
    this.productDiscount,
    required this.pricing,
    this.primaryImage,
    this.images = const [],
  });

  final String id;
  final String barcode;
  final String name;
  final String? description;
  final NamedRef brand;
  final NamedRef category;
  final String? size;
  final int stockQty;
  final String stockStatus; // 'IN_STOCK', 'LOW_STOCK', 'OUT_OF_STOCK'
  final bool excludeBrandDiscount;
  final bool active;
  final DiscountInfo? productDiscount;
  final PricingSummary pricing;
  final ProductImageModel? primaryImage;
  final List<ProductImageModel> images;

  factory ProductModel.fromJson(Map<String, dynamic> json) => ProductModel(
        id: json['id'] as String,
        barcode: json['barcode'] as String,
        name: json['name'] as String,
        description: json['description'] as String?,
        brand: NamedRef.fromJson(json['brand'] as Map<String, dynamic>),
        category: NamedRef.fromJson(json['category'] as Map<String, dynamic>),
        size: json['size'] as String?,
        stockQty: (json['stockQty'] as num).toInt(),
        stockStatus: (json['stockStatus'] as String?) ?? 'IN_STOCK',
        excludeBrandDiscount: (json['excludeBrandDiscount'] as bool?) ?? false,
        active: (json['active'] as bool?) ?? true,
        productDiscount: json['productDiscount'] is Map<String, dynamic>
            ? DiscountInfo.fromJson(json['productDiscount'] as Map<String, dynamic>)
            : null,
        pricing: PricingSummary.fromJson(json['pricing'] as Map<String, dynamic>),
        primaryImage: json['primaryImage'] is Map<String, dynamic>
            ? ProductImageModel.fromJson(json['primaryImage'] as Map<String, dynamic>)
            : null,
        images: json['images'] is List
            ? (json['images'] as List)
                .map((e) => ProductImageModel.fromJson(e as Map<String, dynamic>))
                .toList()
            : const [],
      );
}

class PagedProducts {
  const PagedProducts({
    required this.items,
    required this.page,
    required this.totalItems,
    required this.totalPages,
  });

  final List<ProductModel> items;
  final int page;
  final int totalItems;
  final int totalPages;
}

class DashboardSummary {
  const DashboardSummary({
    required this.totalActiveProducts,
    required this.outOfStockProducts,
    required this.lowStockProducts,
    required this.activeBrands,
    required this.brandsWithActiveDiscount,
    required this.activeCategories,
    required this.totalInventoryValue,
  });

  final int totalActiveProducts;
  final int outOfStockProducts;
  final int lowStockProducts;
  final int activeBrands;
  final int brandsWithActiveDiscount;
  final int activeCategories;
  final double totalInventoryValue;

  factory DashboardSummary.fromJson(Map<String, dynamic> json) => DashboardSummary(
        totalActiveProducts: (json['totalActiveProducts'] as num).toInt(),
        outOfStockProducts: (json['outOfStockProducts'] as num).toInt(),
        lowStockProducts: (json['lowStockProducts'] as num).toInt(),
        activeBrands: (json['activeBrands'] as num).toInt(),
        brandsWithActiveDiscount: (json['brandsWithActiveDiscount'] as num).toInt(),
        activeCategories: (json['activeCategories'] as num).toInt(),
        totalInventoryValue: _toDouble(json['totalInventoryValue']),
      );
}

double _toDouble(dynamic value) {
  if (value == null) return 0;
  if (value is num) return value.toDouble();
  return double.tryParse(value.toString()) ?? 0;
}
