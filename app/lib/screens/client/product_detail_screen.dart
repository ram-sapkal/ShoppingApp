import 'package:flutter/material.dart';

import '../../models/models.dart';
import '../../services/api_service.dart';
import '../../widgets/base64_image_view.dart';

class ProductDetailScreen extends StatefulWidget {
  const ProductDetailScreen({
    super.key,
    required this.apiService,
    required this.productId,
  });

  final ApiService apiService;
  final String productId;

  @override
  State<ProductDetailScreen> createState() => _ProductDetailScreenState();
}

class _ProductDetailScreenState extends State<ProductDetailScreen> {
  ProductModel? _product;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final detail = await widget.apiService.getCatalogProductDetail(widget.productId);
      if (!mounted) return;
      setState(() => _product = detail);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(title: Text(_product?.name ?? 'Product Details')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(child: Text(_error!))
              : _buildDetail(context, cs, _product!),
    );
  }

  Widget _buildDetail(BuildContext context, ColorScheme cs, ProductModel p) {
    final gallery = p.images.isNotEmpty
        ? p.images.map((e) => e.imageBase64 ?? e.thumbnailBase64).toList()
        : [p.primaryImage?.thumbnailBase64];

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        SizedBox(
          height: 280,
          child: PageView.builder(
            itemCount: gallery.length,
            itemBuilder: (_, i) => Base64ImageView(
              base64Data: gallery[i],
              fit: BoxFit.contain,
              borderRadius: BorderRadius.circular(12),
            ),
          ),
        ),
        const SizedBox(height: 16),
        Row(
          children: [
            Chip(label: Text(p.brand.name)),
            const SizedBox(width: 8),
            Chip(label: Text(p.category.name)),
            if (p.size != null && p.size!.isNotEmpty) ...[
              const SizedBox(width: 8),
              Chip(label: Text('Size ${p.size}')),
            ],
          ],
        ),
        const SizedBox(height: 10),
        Text(p.name, style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.bold)),
        const SizedBox(height: 4),
        Text('Barcode: ${p.barcode}', style: TextStyle(color: cs.onSurfaceVariant)),
        const SizedBox(height: 16),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  crossAxisAlignment: CrossAxisAlignment.end,
                  children: [
                    Text(
                      '₹${p.pricing.finalPrice.toStringAsFixed(2)}',
                      style: Theme.of(context).textTheme.headlineMedium?.copyWith(
                            fontWeight: FontWeight.bold,
                            color: cs.primary,
                          ),
                    ),
                    if (p.pricing.hasDiscount) ...[
                      const SizedBox(width: 10),
                      Text(
                        '₹${p.pricing.originalPrice.toStringAsFixed(2)}',
                        style: TextStyle(
                          fontSize: 16,
                          color: cs.onSurfaceVariant,
                          decoration: TextDecoration.lineThrough,
                        ),
                      ),
                    ],
                  ],
                ),
                if (p.pricing.hasDiscount) ...[
                  const SizedBox(height: 8),
                  Text(
                    'You save ₹${p.pricing.effectiveDiscountAmount.toStringAsFixed(2)} '
                    '(${p.pricing.effectiveDiscountPercent.toStringAsFixed(1)}%) '
                    '• Applied by ${p.pricing.discountSource == 'BRAND' ? 'Brand Sale' : 'Product Discount'}',
                    style: const TextStyle(color: Colors.green, fontWeight: FontWeight.w600),
                  ),
                ],
                const SizedBox(height: 8),
                Text('Stock Available: ${p.stockQty} (${p.stockStatus.replaceAll('_', ' ')})'),
              ],
            ),
          ),
        ),
        if (p.description != null && p.description!.isNotEmpty) ...[
          const SizedBox(height: 16),
          Text('Description', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 6),
          Text(p.description!),
        ],
      ],
    );
  }
}
