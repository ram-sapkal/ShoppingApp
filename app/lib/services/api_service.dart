import '../models/models.dart';
import '../security/encrypted_api_client.dart';
import '../security/token_storage.dart';

class ApiService {
  ApiService({
    required EncryptedApiClient client,
    required TokenStorage tokenStorage,
  })  : _client = client,
        _tokenStorage = tokenStorage;

  final EncryptedApiClient _client;
  final TokenStorage _tokenStorage;

  // ==================== Auth ====================

  Future<UserProfile> login({required String email, required String password}) async {
    final data = await _client.post(
      '/api/v1/auth/login',
      body: {'email': email.trim(), 'password': password},
      auth: false,
    ) as Map<String, dynamic>;
    await _tokenStorage.saveTokens(
      accessToken: data['accessToken'] as String,
      refreshToken: data['refreshToken'] as String,
    );
    return UserProfile.fromJson(data['user'] as Map<String, dynamic>);
  }

  Future<UserProfile> registerClient({
    required String fullName,
    required String email,
    required String password,
  }) async {
    final data = await _client.post(
      '/api/v1/auth/register',
      body: {
        'fullName': fullName.trim(),
        'email': email.trim(),
        'password': password,
      },
      auth: false,
    ) as Map<String, dynamic>;
    await _tokenStorage.saveTokens(
      accessToken: data['accessToken'] as String,
      refreshToken: data['refreshToken'] as String,
    );
    return UserProfile.fromJson(data['user'] as Map<String, dynamic>);
  }

  Future<UserProfile?> tryRestoreSession() async {
    final token = await _tokenStorage.getAccessToken();
    if (token == null || token.isEmpty) return null;
    try {
      final data = await _client.get('/api/v1/auth/me') as Map<String, dynamic>;
      return UserProfile.fromJson(data);
    } catch (_) {
      await _tokenStorage.clear();
      return null;
    }
  }

  Future<void> logout() async {
    final refresh = await _tokenStorage.getRefreshToken();
    try {
      await _client.post(
        '/api/v1/auth/logout',
        body: refresh == null ? <String, dynamic>{} : {'refreshToken': refresh},
      );
    } catch (_) {
      // Clear local tokens even if network fails
    } finally {
      await _tokenStorage.clear();
    }
  }

  // ==================== Client Viewer Catalog ====================

  Future<PagedProducts> getCatalogProducts({
    String? query,
    String? brandId,
    String? categoryId,
    bool inStock = false,
    bool onSale = false,
    String sort = 'newest',
    int page = 1,
    int limit = 20,
  }) async {
    final params = <String, String>{
      'sort': sort,
      'include_thumbnails': 'true',
      'page': '$page',
      'limit': '$limit',
      if (query != null && query.trim().isNotEmpty) 'q': query.trim(),
      if (brandId != null && brandId.isNotEmpty) 'brand_id': brandId,
      if (categoryId != null && categoryId.isNotEmpty) 'category_id': categoryId,
      if (inStock) 'in_stock': 'true',
      if (onSale) 'on_sale': 'true',
    };
    final data = await _client.get('/api/v1/catalog/products', query: params)
        as Map<String, dynamic>;
    return _parsePagedProducts(data);
  }

  Future<ProductModel> getCatalogProductDetail(String id) async {
    final data = await _client.get('/api/v1/catalog/products/$id') as Map<String, dynamic>;
    return ProductModel.fromJson(data);
  }

  Future<ProductModel> lookupByBarcode(String barcode) async {
    final data = await _client.get('/api/v1/catalog/products/barcode/${Uri.encodeComponent(barcode.trim())}')
        as Map<String, dynamic>;
    return ProductModel.fromJson(data);
  }

  Future<List<BrandModel>> getCatalogBrands() async {
    final list = await _client.get('/api/v1/catalog/brands') as List<dynamic>;
    return list.map((e) => BrandModel.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<List<CategoryModel>> getCatalogCategories() async {
    final list = await _client.get('/api/v1/catalog/categories') as List<dynamic>;
    return list.map((e) => CategoryModel.fromJson(e as Map<String, dynamic>)).toList();
  }

  // ==================== Admin ====================

  Future<DashboardSummary> getDashboardSummary() async {
    final data = await _client.get('/api/v1/admin/dashboard/summary') as Map<String, dynamic>;
    return DashboardSummary.fromJson(data);
  }

  Future<PagedProducts> getAdminProducts({String? query, int page = 1, int limit = 30}) async {
    final params = <String, String>{
      'include_thumbnails': 'true',
      'page': '$page',
      'limit': '$limit',
      if (query != null && query.trim().isNotEmpty) 'q': query.trim(),
    };
    final data = await _client.get('/api/v1/admin/products', query: params)
        as Map<String, dynamic>;
    return _parsePagedProducts(data);
  }

  Future<ProductModel> getAdminProductDetail(String id) async {
    final data = await _client.get('/api/v1/admin/products/$id') as Map<String, dynamic>;
    return ProductModel.fromJson(data);
  }

  Future<ProductModel> createProduct(Map<String, dynamic> payload) async {
    final data = await _client.post('/api/v1/admin/products', body: payload) as Map<String, dynamic>;
    return ProductModel.fromJson(data);
  }

  Future<ProductModel> updateProduct(String id, Map<String, dynamic> payload) async {
    final data = await _client.patch('/api/v1/admin/products/$id', body: payload) as Map<String, dynamic>;
    return ProductModel.fromJson(data);
  }

  Future<ProductModel> adjustStock({
    required String productId,
    required String mode, // 'SET' or 'DELTA'
    required int qty,
  }) async {
    final data = await _client.patch(
      '/api/v1/admin/products/$productId/stock',
      body: {'mode': mode, 'qty': qty},
    ) as Map<String, dynamic>;
    return ProductModel.fromJson(data);
  }

  Future<void> deleteProduct(String id) async {
    await _client.delete('/api/v1/admin/products/$id');
  }

  Future<ProductImageModel> uploadProductImage({
    required String productId,
    required String imageBase64,
    bool primary = true,
    String? altText,
  }) async {
    final body = <String, dynamic>{
      'imageBase64': imageBase64,
      'primary': primary,
      if (altText != null && altText.trim().isNotEmpty) 'altText': altText.trim(),
    };
    final data = await _client.post('/api/v1/admin/products/$productId/images', body: body)
        as Map<String, dynamic>;
    return ProductImageModel.fromJson(data);
  }

  Future<List<BrandModel>> getAdminBrands() async {
    final list = await _client.get('/api/v1/admin/brands') as List<dynamic>;
    return list.map((e) => BrandModel.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<BrandModel> createBrand({required String name, String? description}) async {
    final body = <String, dynamic>{
      'name': name.trim(),
      if (description != null && description.trim().isNotEmpty) 'description': description.trim(),
    };
    final data = await _client.post('/api/v1/admin/brands', body: body) as Map<String, dynamic>;
    return BrandModel.fromJson(data);
  }

  Future<List<BrandDiscountPreviewItem>> previewBrandDiscount({
    required String brandId,
    required String type,
    required double value,
    required bool active,
    String? note,
  }) async {
    final body = <String, dynamic>{
      'type': type,
      'value': value,
      'active': active,
      if (note != null && note.trim().isNotEmpty) 'note': note.trim(),
    };
    final data = await _client.post('/api/v1/admin/brands/$brandId/discount/preview', body: body)
        as Map<String, dynamic>;
    final list = data['products'] as List<dynamic>;
    return list
        .map((e) => BrandDiscountPreviewItem.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<int> applyBrandDiscount({
    required String brandId,
    required String type,
    required double value,
    required bool active,
    String? note,
  }) async {
    final body = <String, dynamic>{
      'type': type,
      'value': value,
      'active': active,
      if (note != null && note.trim().isNotEmpty) 'note': note.trim(),
    };
    final data = await _client.put('/api/v1/admin/brands/$brandId/discount', body: body)
        as Map<String, dynamic>;
    return (data['affectedProducts'] as num?)?.toInt() ?? 0;
  }

  Future<void> clearBrandDiscount(String brandId) async {
    await _client.delete('/api/v1/admin/brands/$brandId/discount');
  }

  Future<List<CategoryModel>> getAdminCategories() async {
    final list = await _client.get('/api/v1/admin/categories') as List<dynamic>;
    return list.map((e) => CategoryModel.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<CategoryModel> createCategory({required String name}) async {
    final data = await _client.post('/api/v1/admin/categories', body: {'name': name.trim()})
        as Map<String, dynamic>;
    return CategoryModel.fromJson(data);
  }

  Future<void> deleteCategory(String id) async {
    await _client.delete('/api/v1/admin/categories/$id');
  }

  PagedProducts _parsePagedProducts(Map<String, dynamic> json) {
    final items = (json['data'] as List<dynamic>)
        .map((e) => ProductModel.fromJson(e as Map<String, dynamic>))
        .toList();
    final pageInfo = json['pagination'] as Map<String, dynamic>;
    return PagedProducts(
      items: items,
      page: (pageInfo['page'] as num).toInt(),
      totalItems: (pageInfo['totalItems'] as num).toInt(),
      totalPages: (pageInfo['totalPages'] as num).toInt(),
    );
  }
}
