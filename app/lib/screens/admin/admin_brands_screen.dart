import 'package:flutter/material.dart';

import '../../models/models.dart';
import '../../services/api_service.dart';

class AdminBrandsScreen extends StatefulWidget {
  const AdminBrandsScreen({super.key, required this.apiService});

  final ApiService apiService;

  @override
  State<AdminBrandsScreen> createState() => _AdminBrandsScreenState();
}

class _AdminBrandsScreenState extends State<AdminBrandsScreen> {
  List<BrandModel> _brands = [];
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
      final list = await widget.apiService.getAdminBrands();
      if (!mounted) return;
      setState(() => _brands = list);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _addBrandDialog() async {
    final nameCtrl = TextEditingController();
    final descCtrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('New Brand'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Brand Name *')),
            const SizedBox(height: 10),
            TextField(controller: descCtrl, decoration: const InputDecoration(labelText: 'Description')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Create')),
        ],
      ),
    );
    if (ok == true && nameCtrl.text.trim().isNotEmpty && mounted) {
      try {
        await widget.apiService.createBrand(name: nameCtrl.text, description: descCtrl.text);
        _load();
      } catch (e) {
        if (!mounted) return;
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('$e')));
      }
    }
    nameCtrl.dispose();
    descCtrl.dispose();
  }

  Future<void> _openBrandDiscountSheet(BrandModel brand) async {
    final changed = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      builder: (_) => _BrandDiscountSheet(apiService: widget.apiService, brand: brand),
    );
    if (changed == true) _load();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _addBrandDialog,
        icon: const Icon(Icons.add),
        label: const Text('Add Brand'),
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _error != null
              ? Center(child: Text(_error!))
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView.separated(
                    padding: const EdgeInsets.fromLTRB(12, 12, 12, 88),
                    itemCount: _brands.length,
                    separatorBuilder: (_, __) => const SizedBox(height: 8),
                    itemBuilder: (_, i) {
                      final b = _brands[i];
                      final hasSale = b.discount.currentlyEffective;
                      return Card(
                        child: ListTile(
                          title: Text(b.name, style: const TextStyle(fontWeight: FontWeight.w600)),
                          subtitle: Text(
                            '${b.productCount} products • '
                            '${hasSale ? 'Brand Sale: ${b.discount.badgeLabel}' : 'No active brand discount'}',
                          ),
                          trailing: FilledButton.tonalIcon(
                            onPressed: () => _openBrandDiscountSheet(b),
                            icon: const Icon(Icons.local_offer_outlined, size: 18),
                            label: const Text('Discount'),
                          ),
                        ),
                      );
                    },
                  ),
                ),
    );
  }
}

class _BrandDiscountSheet extends StatefulWidget {
  const _BrandDiscountSheet({required this.apiService, required this.brand});

  final ApiService apiService;
  final BrandModel brand;

  @override
  State<_BrandDiscountSheet> createState() => _BrandDiscountSheetState();
}

class _BrandDiscountSheetState extends State<_BrandDiscountSheet> {
  late String _type;
  late final TextEditingController _valCtrl;
  final _noteCtrl = TextEditingController();
  late bool _active;
  List<BrandDiscountPreviewItem>? _preview;
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _type = widget.brand.discount.type ?? 'PERCENTAGE';
    _valCtrl = TextEditingController(text: widget.brand.discount.value.toStringAsFixed(0));
    _active = widget.brand.discount.active;
  }

  @override
  void dispose() {
    _valCtrl.dispose();
    _noteCtrl.dispose();
    super.dispose();
  }

  Future<void> _previewDiscount() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final val = double.tryParse(_valCtrl.text.trim()) ?? 0;
      final items = await widget.apiService.previewBrandDiscount(
        brandId: widget.brand.id,
        type: _type,
        value: val,
        active: true,
        note: _noteCtrl.text,
      );
      if (!mounted) return;
      setState(() => _preview = items);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _apply() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final val = double.tryParse(_valCtrl.text.trim()) ?? 0;
      final affected = await widget.apiService.applyBrandDiscount(
        brandId: widget.brand.id,
        type: _type,
        value: val,
        active: _active && val > 0,
        note: _noteCtrl.text,
      );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Brand discount applied ($affected products updated).')),
      );
      Navigator.pop(context, true);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _clear() async {
    setState(() => _busy = true);
    try {
      await widget.apiService.clearBrandDiscount(widget.brand.id);
      if (!mounted) return;
      Navigator.pop(context, true);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.fromLTRB(20, 20, 20, MediaQuery.of(context).viewInsets.bottom + 20),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Brand Discount: ${widget.brand.name}',
              style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                Expanded(
                  child: DropdownButtonFormField<String>(
                    initialValue: _type,
                    decoration: const InputDecoration(labelText: 'Type'),
                    items: const [
                      DropdownMenuItem(value: 'PERCENTAGE', child: Text('Percentage (%)')),
                      DropdownMenuItem(value: 'FIXED', child: Text('Fixed (₹)')),
                    ],
                    onChanged: (v) => setState(() => _type = v ?? 'PERCENTAGE'),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: TextField(
                    controller: _valCtrl,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(labelText: 'Value'),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            TextField(controller: _noteCtrl, decoration: const InputDecoration(labelText: 'Note (audit trail)')),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Discount Active'),
              value: _active,
              onChanged: (v) => setState(() => _active = v),
            ),
            if (_error != null) ...[
              Text(_error!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
              const SizedBox(height: 8),
            ],
            Row(
              children: [
                Expanded(
                  child: OutlinedButton(
                    onPressed: _busy ? null : _previewDiscount,
                    child: const Text('Preview Impact'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: FilledButton(
                    onPressed: _busy ? null : _apply,
                    child: const Text('Apply'),
                  ),
                ),
              ],
            ),
            TextButton(
              onPressed: _busy ? null : _clear,
              child: const Text('Clear Brand Discount'),
            ),
            if (_preview != null) ...[
              const Divider(),
              Text('Preview (${_preview!.length} products)', style: const TextStyle(fontWeight: FontWeight.bold)),
              const SizedBox(height: 6),
              ..._preview!.take(10).map((item) => ListTile(
                    dense: true,
                    contentPadding: EdgeInsets.zero,
                    title: Text(item.name),
                    subtitle: Text(item.excludedFromBrandDiscount ? 'Excluded from brand sale' : item.barcode),
                    trailing: Text(
                      '₹${item.currentFinalPrice.toStringAsFixed(0)} → ₹${item.previewFinalPrice.toStringAsFixed(0)}',
                      style: const TextStyle(fontWeight: FontWeight.w600),
                    ),
                  )),
            ],
          ],
        ),
      ),
    );
  }
}
