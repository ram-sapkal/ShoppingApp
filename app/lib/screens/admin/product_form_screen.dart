import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';

import '../../models/models.dart';
import '../../services/api_service.dart';
import '../../widgets/base64_image_view.dart';
import '../barcode_scanner_screen.dart';

class ProductFormScreen extends StatefulWidget {
  const ProductFormScreen({
    super.key,
    required this.apiService,
    this.existingProductId,
  });

  final ApiService apiService;
  final String? existingProductId;

  @override
  State<ProductFormScreen> createState() => _ProductFormScreenState();
}

class _ProductFormScreenState extends State<ProductFormScreen> {
  final _formKey = GlobalKey<FormState>();
  final _barcodeCtrl = TextEditingController();
  final _nameCtrl = TextEditingController();
  final _descCtrl = TextEditingController();
  final _sizeCtrl = TextEditingController();
  final _stockCtrl = TextEditingController(text: '0');
  final _priceCtrl = TextEditingController();
  final _discountValueCtrl = TextEditingController(text: '0');

  List<BrandModel> _brands = [];
  List<CategoryModel> _categories = [];
  String? _selectedBrandId;
  String? _selectedCategoryId;

  String _discountType = 'PERCENTAGE';
  bool _discountActive = false;
  bool _excludeBrandDiscount = false;

  String? _pickedImageBase64;
  String? _existingImageBase64;

  bool _loading = true;
  bool _saving = false;
  String? _error;

  bool get _isEdit => widget.existingProductId != null;

  @override
  void initState() {
    super.initState();
    _initData();
  }

  @override
  void dispose() {
    _barcodeCtrl.dispose();
    _nameCtrl.dispose();
    _descCtrl.dispose();
    _sizeCtrl.dispose();
    _stockCtrl.dispose();
    _priceCtrl.dispose();
    _discountValueCtrl.dispose();
    super.dispose();
  }

  Future<void> _initData() async {
    try {
      final brands = await widget.apiService.getAdminBrands();
      final categories = await widget.apiService.getAdminCategories();
      ProductModel? existing;
      if (_isEdit) {
        existing = await widget.apiService.getAdminProductDetail(widget.existingProductId!);
      }
      if (!mounted) return;
      setState(() {
        _brands = brands;
        _categories = categories;
        if (existing != null) {
          _barcodeCtrl.text = existing.barcode;
          _nameCtrl.text = existing.name;
          _descCtrl.text = existing.description ?? '';
          _sizeCtrl.text = existing.size ?? '';
          _stockCtrl.text = '${existing.stockQty}';
          _priceCtrl.text = existing.pricing.originalPrice.toStringAsFixed(2);
          _selectedBrandId = existing.brand.id;
          _selectedCategoryId = existing.category.id;
          _excludeBrandDiscount = existing.excludeBrandDiscount;
          final d = existing.productDiscount;
          if (d != null) {
            _discountType = d.type ?? 'PERCENTAGE';
            _discountValueCtrl.text = d.value.toStringAsFixed(2);
            _discountActive = d.active;
          }
          if (existing.images.isNotEmpty) {
            _existingImageBase64 = existing.images.first.imageBase64 ?? existing.images.first.thumbnailBase64;
          }
        } else {
          _selectedBrandId = brands.isNotEmpty ? brands.first.id : null;
          _selectedCategoryId = categories.isNotEmpty ? categories.first.id : null;
        }
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
        _loading = false;
      });
    }
  }

  Future<void> _scanBarcode() async {
    final code = await Navigator.of(context).push<String>(
      MaterialPageRoute(builder: (_) => const BarcodeScannerScreen(title: 'Scan Product Barcode')),
    );
    if (code != null) {
      setState(() => _barcodeCtrl.text = code);
    }
  }

  Future<void> _pickImage(ImageSource source) async {
    try {
      final picker = ImagePicker();
      final file = await picker.pickImage(
        source: source,
        maxWidth: 1200,
        maxHeight: 1200,
        imageQuality: 82,
      );
      if (file == null) return;
      final bytes = await file.readAsBytes();
      if (bytes.length > 2 * 1024 * 1024) {
        if (!mounted) return;
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Image must be smaller than 2 MB.')),
        );
        return;
      }
      setState(() => _pickedImageBase64 = base64Encode(bytes));
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Image error: $e')));
    }
  }

  Future<void> _save() async {
    if (!_formKey.currentState!.validate()) return;
    if (_selectedBrandId == null || _selectedCategoryId == null) {
      setState(() => _error = 'Create at least one Brand and Category first.');
      return;
    }

    setState(() {
      _saving = true;
      _error = null;
    });

    final discountVal = double.tryParse(_discountValueCtrl.text.trim()) ?? 0;
    final payload = <String, dynamic>{
      'barcode': _barcodeCtrl.text.trim(),
      'name': _nameCtrl.text.trim(),
      'description': _descCtrl.text.trim(),
      'brandId': _selectedBrandId,
      'categoryId': _selectedCategoryId,
      'size': _sizeCtrl.text.trim(),
      'stockQty': int.parse(_stockCtrl.text.trim()),
      'price': double.parse(_priceCtrl.text.trim()),
      'excludeBrandDiscount': _excludeBrandDiscount,
      'discount': {
        'type': _discountType,
        'value': discountVal,
        'active': _discountActive && discountVal > 0,
      },
    };

    try {
      if (_isEdit) {
        await widget.apiService.updateProduct(widget.existingProductId!, payload);
        if (_pickedImageBase64 != null) {
          await widget.apiService.uploadProductImage(
            productId: widget.existingProductId!,
            imageBase64: _pickedImageBase64!,
            primary: true,
          );
        }
      } else {
        if (_pickedImageBase64 != null) {
          payload['images'] = [
            {
              'imageBase64': _pickedImageBase64,
              'primary': true,
              'altText': _nameCtrl.text.trim(),
            }
          ];
        }
        await widget.apiService.createProduct(payload);
      }
      if (!mounted) return;
      Navigator.of(context).pop(true);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(_isEdit ? 'Edit Product' : 'Add Product')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : Form(
              key: _formKey,
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  SizedBox(
                    height: 170,
                    child: Base64ImageView(
                      base64Data: _pickedImageBase64 ?? _existingImageBase64,
                      fit: BoxFit.contain,
                      borderRadius: BorderRadius.circular(12),
                    ),
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () => _pickImage(ImageSource.gallery),
                          icon: const Icon(Icons.photo_library_outlined),
                          label: const Text('Gallery'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: OutlinedButton.icon(
                          onPressed: () => _pickImage(ImageSource.camera),
                          icon: const Icon(Icons.camera_alt_outlined),
                          label: const Text('Camera'),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 16),
                  Row(
                    children: [
                      Expanded(
                        child: TextFormField(
                          controller: _barcodeCtrl,
                          decoration: const InputDecoration(labelText: 'Barcode *'),
                          validator: (v) =>
                              (v == null || v.trim().length < 3) ? 'Min 3 chars' : null,
                        ),
                      ),
                      const SizedBox(width: 8),
                      IconButton.filledTonal(
                        tooltip: 'Scan Barcode',
                        onPressed: _scanBarcode,
                        icon: const Icon(Icons.qr_code_scanner_rounded),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _nameCtrl,
                    decoration: const InputDecoration(labelText: 'Product Name *'),
                    validator: (v) => (v == null || v.trim().isEmpty) ? 'Required' : null,
                  ),
                  const SizedBox(height: 12),
                  DropdownButtonFormField<String>(
                    initialValue: _selectedBrandId,
                    decoration: const InputDecoration(labelText: 'Brand *'),
                    items: _brands
                        .map((b) => DropdownMenuItem(value: b.id, child: Text(b.name)))
                        .toList(),
                    onChanged: (v) => setState(() => _selectedBrandId = v),
                    validator: (v) => v == null ? 'Select a brand' : null,
                  ),
                  const SizedBox(height: 12),
                  DropdownButtonFormField<String>(
                    initialValue: _selectedCategoryId,
                    decoration: const InputDecoration(labelText: 'Category *'),
                    items: _categories
                        .map((c) => DropdownMenuItem(value: c.id, child: Text(c.name)))
                        .toList(),
                    onChanged: (v) => setState(() => _selectedCategoryId = v),
                    validator: (v) => v == null ? 'Select a category' : null,
                  ),
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      Expanded(
                        child: TextFormField(
                          controller: _priceCtrl,
                          keyboardType: const TextInputType.numberWithOptions(decimal: true),
                          decoration: const InputDecoration(labelText: 'Price (₹) *'),
                          validator: (v) =>
                              (double.tryParse(v ?? '') ?? -1) < 0 ? 'Invalid price' : null,
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: TextFormField(
                          controller: _stockCtrl,
                          keyboardType: TextInputType.number,
                          decoration: const InputDecoration(labelText: 'Stock Qty *'),
                          validator: (v) =>
                              (int.tryParse(v ?? '') ?? -1) < 0 ? 'Invalid stock' : null,
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _sizeCtrl,
                    decoration: const InputDecoration(labelText: 'Size (e.g. M, L, 42, 500ml)'),
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _descCtrl,
                    maxLines: 2,
                    decoration: const InputDecoration(labelText: 'Description'),
                  ),
                  const SizedBox(height: 16),
                  const Text('Product-Level Discount', style: TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: DropdownButtonFormField<String>(
                          initialValue: _discountType,
                          decoration: const InputDecoration(labelText: 'Type'),
                          items: const [
                            DropdownMenuItem(value: 'PERCENTAGE', child: Text('Percentage (%)')),
                            DropdownMenuItem(value: 'FIXED', child: Text('Fixed (₹)')),
                          ],
                          onChanged: (v) => setState(() => _discountType = v ?? 'PERCENTAGE'),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Expanded(
                        child: TextFormField(
                          controller: _discountValueCtrl,
                          keyboardType: const TextInputType.numberWithOptions(decimal: true),
                          decoration: const InputDecoration(labelText: 'Discount Value'),
                        ),
                      ),
                    ],
                  ),
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Activate product discount'),
                    value: _discountActive,
                    onChanged: (v) => setState(() => _discountActive = v),
                  ),
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Exclude from brand-wide discount sales'),
                    value: _excludeBrandDiscount,
                    onChanged: (v) => setState(() => _excludeBrandDiscount = v),
                  ),
                  if (_error != null) ...[
                    const SizedBox(height: 8),
                    Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
                  ],
                  const SizedBox(height: 16),
                  FilledButton(
                    onPressed: _saving ? null : _save,
                    style: FilledButton.styleFrom(padding: const EdgeInsets.symmetric(vertical: 14)),
                    child: _saving
                        ? const SizedBox(height: 20, width: 20, child: CircularProgressIndicator(strokeWidth: 2))
                        : Text(_isEdit ? 'Save Changes' : 'Create Product'),
                  ),
                ],
              ),
            ),
    );
  }
}
