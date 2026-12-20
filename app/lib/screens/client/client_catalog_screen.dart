import 'package:flutter/material.dart';

import '../../models/models.dart';
import '../../services/api_service.dart';
import '../../widgets/base64_image_view.dart';
import '../barcode_scanner_screen.dart';
import 'product_detail_screen.dart';

class ClientCatalogScreen extends StatefulWidget {
  const ClientCatalogScreen({
    super.key,
    required this.apiService,
    required this.user,
    required this.onLogout,
  });

  final ApiService apiService;
  final UserProfile user;
  final VoidCallback onLogout;

  @override
  State<ClientCatalogScreen> createState() => _ClientCatalogScreenState();
}

class _ClientCatalogScreenState extends State<ClientCatalogScreen> {
  final _searchCtrl = TextEditingController();

  List<ProductModel> _products = [];
  List<BrandModel> _brands = [];
  List<CategoryModel> _categories = [];

  String? _selectedBrandId;
  String? _selectedCategoryId;
  bool _onSaleOnly = false;
  bool _inStockOnly = false;
  String _sort = 'newest';
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadInitial();
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadInitial() async {
    try {
      final results = await Future.wait([
        widget.apiService.getCatalogBrands(),
        widget.apiService.getCatalogCategories(),
      ]);
      if (!mounted) return;
      setState(() {
        _brands = results[0] as List<BrandModel>;
        _categories = results[1] as List<CategoryModel>;
      });
    } catch (_) {
      // Catalog products call will surface any error
    }
    await _loadProducts();
  }

  Future<void> _loadProducts() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final page = await widget.apiService.getCatalogProducts(
        query: _searchCtrl.text,
        brandId: _selectedBrandId,
        categoryId: _selectedCategoryId,
        onSale: _onSaleOnly,
        inStock: _inStockOnly,
        sort: _sort,
        limit: 40,
      );
      if (!mounted) return;
      setState(() => _products = page.items);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _scanAndOpenProduct() async {
    final code = await Navigator.of(context).push<String>(
      MaterialPageRoute(builder: (_) => const BarcodeScannerScreen(title: 'Scan Product Barcode')),
    );
    if (code == null || !mounted) return;
    try {
      final product = await widget.apiService.lookupByBarcode(code);
      if (!mounted) return;
      await Navigator.of(context).push(
        MaterialPageRoute(
          builder: (_) => ProductDetailScreen(apiService: widget.apiService, productId: product.id),
        ),
      );
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Barcode "$code": $e')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Shop Catalog'),
        actions: [
          IconButton(
            tooltip: 'Scan Barcode',
            onPressed: _scanAndOpenProduct,
            icon: const Icon(Icons.qr_code_scanner_rounded),
          ),
          IconButton(
            tooltip: 'Logout',
            onPressed: widget.onLogout,
            icon: const Icon(Icons.logout_rounded),
          ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 12, 12, 6),
            child: Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _searchCtrl,
                    decoration: InputDecoration(
                      hintText: 'Search products or barcode...',
                      prefixIcon: const Icon(Icons.search),
                      isDense: true,
                      suffixIcon: _searchCtrl.text.isNotEmpty
                          ? IconButton(
                              onPressed: () {
                                _searchCtrl.clear();
                                _loadProducts();
                              },
                              icon: const Icon(Icons.clear),
                            )
                          : null,
                    ),
                    onSubmitted: (_) => _loadProducts(),
                  ),
                ),
                const SizedBox(width: 8),
                PopupMenuButton<String>(
                  tooltip: 'Sort',
                  initialValue: _sort,
                  icon: const Icon(Icons.sort_rounded),
                  onSelected: (val) {
                    setState(() => _sort = val);
                    _loadProducts();
                  },
                  itemBuilder: (_) => const [
                    PopupMenuItem(value: 'newest', child: Text('Newest')),
                    PopupMenuItem(value: 'price_asc', child: Text('Price: Low to High')),
                    PopupMenuItem(value: 'price_desc', child: Text('Price: High to Low')),
                    PopupMenuItem(value: 'discount_desc', child: Text('Highest Discount')),
                    PopupMenuItem(value: 'name_asc', child: Text('Name A-Z')),
                  ],
                ),
              ],
            ),
          ),
          SizedBox(
            height: 44,
            child: ListView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 12),
              children: [
                FilterChip(
                  label: const Text('On Sale'),
                  selected: _onSaleOnly,
                  onSelected: (v) {
                    setState(() => _onSaleOnly = v);
                    _loadProducts();
                  },
                ),
                const SizedBox(width: 6),
                FilterChip(
                  label: const Text('In Stock'),
                  selected: _inStockOnly,
                  onSelected: (v) {
                    setState(() => _inStockOnly = v);
                    _loadProducts();
                  },
                ),
                const SizedBox(width: 6),
                ..._brands.map((b) => Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: FilterChip(
                        label: Text(b.discount.currentlyEffective
                            ? '${b.name} (${b.discount.badgeLabel})'
                            : b.name),
                        selected: _selectedBrandId == b.id,
                        onSelected: (v) {
                          setState(() => _selectedBrandId = v ? b.id : null);
                          _loadProducts();
                        },
                      ),
                    )),
                ..._categories.map((c) => Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: FilterChip(
                        label: Text(c.name),
                        selected: _selectedCategoryId == c.id,
                        onSelected: (v) {
                          setState(() => _selectedCategoryId = v ? c.id : null);
                          _loadProducts();
                        },
                      ),
                    )),
              ],
            ),
          ),
          const Divider(height: 1),
          Expanded(
            child: RefreshIndicator(
              onRefresh: _loadProducts,
              child: _buildBody(cs),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildBody(ColorScheme cs) {
    if (_loading) {
      return const Center(child: CircularProgressIndicator());
    }
    if (_error != null) {
      return Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(_error!, textAlign: TextAlign.center),
              const SizedBox(height: 12),
              FilledButton(onPressed: _loadProducts, child: const Text('Retry')),
            ],
          ),
        ),
      );
    }
    if (_products.isEmpty) {
      return const Center(child: Text('No products found.'));
    }

    return LayoutBuilder(
      builder: (context, constraints) {
        final crossAxisCount = constraints.maxWidth >= 900
            ? 4
            : constraints.maxWidth >= 600
                ? 3
                : 2;
        return GridView.builder(
          padding: const EdgeInsets.all(12),
          gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: crossAxisCount,
            childAspectRatio: 0.72,
            crossAxisSpacing: 10,
            mainAxisSpacing: 10,
          ),
          itemCount: _products.length,
          itemBuilder: (context, i) => _ProductCard(
            product: _products[i],
            onTap: () => Navigator.of(context).push(
              MaterialPageRoute(
                builder: (_) => ProductDetailScreen(
                  apiService: widget.apiService,
                  productId: _products[i].id,
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}

class _ProductCard extends StatelessWidget {
  const _ProductCard({required this.product, required this.onTap});

  final ProductModel product;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final p = product.pricing;
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(
              child: Stack(
                fit: StackFit.expand,
                children: [
                  Base64ImageView(base64Data: product.primaryImage?.thumbnailBase64),
                  if (p.hasDiscount)
                    Positioned(
                      top: 8,
                      left: 8,
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
                        decoration: BoxDecoration(
                          color: p.discountSource == 'BRAND' ? Colors.deepOrange : cs.error,
                          borderRadius: BorderRadius.circular(6),
                        ),
                        child: Text(
                          '${p.effectiveDiscountPercent.toStringAsFixed(0)}% OFF'
                          '${p.discountSource == 'BRAND' ? ' • Brand' : ''}',
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 10,
                            fontWeight: FontWeight.bold,
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.all(8),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    product.brand.name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(fontSize: 11, color: cs.primary, fontWeight: FontWeight.w600),
                  ),
                  Text(
                    product.name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13),
                  ),
                  const SizedBox(height: 2),
                  if (product.size != null && product.size!.isNotEmpty)
                    Text('Size: ${product.size}', style: TextStyle(fontSize: 11, color: cs.onSurfaceVariant)),
                  const SizedBox(height: 4),
                  Row(
                    children: [
                      Text(
                        '₹${p.finalPrice.toStringAsFixed(2)}',
                        style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 14),
                      ),
                      if (p.hasDiscount) ...[
                        const SizedBox(width: 6),
                        Flexible(
                          child: Text(
                            '₹${p.originalPrice.toStringAsFixed(2)}',
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              fontSize: 11,
                              color: cs.onSurfaceVariant,
                              decoration: TextDecoration.lineThrough,
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                  const SizedBox(height: 2),
                  Text(
                    product.stockStatus == 'OUT_OF_STOCK'
                        ? 'Out of stock'
                        : product.stockStatus == 'LOW_STOCK'
                            ? 'Only ${product.stockQty} left'
                            : 'In stock',
                    style: TextStyle(
                      fontSize: 10,
                      color: product.stockStatus == 'OUT_OF_STOCK'
                          ? cs.error
                          : product.stockStatus == 'LOW_STOCK'
                              ? Colors.orange.shade800
                              : Colors.green.shade700,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
