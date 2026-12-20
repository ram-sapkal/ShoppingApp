import 'package:flutter/material.dart';

import '../../models/models.dart';
import '../../services/api_service.dart';

class AdminDashboardScreen extends StatefulWidget {
  const AdminDashboardScreen({super.key, required this.apiService});

  final ApiService apiService;

  @override
  State<AdminDashboardScreen> createState() => _AdminDashboardScreenState();
}

class _AdminDashboardScreenState extends State<AdminDashboardScreen> {
  DashboardSummary? _summary;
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
      final s = await widget.apiService.getDashboardSummary();
      if (!mounted) return;
      setState(() => _summary = s);
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Center(child: CircularProgressIndicator());
    if (_error != null) {
      return Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(_error!),
            const SizedBox(height: 12),
            FilledButton(onPressed: _load, child: const Text('Retry')),
          ],
        ),
      );
    }

    final s = _summary!;
    final cards = [
      _StatCard('Active Products', '${s.totalActiveProducts}', Icons.inventory_2, Colors.blue),
      _StatCard('Inventory Value', '₹${s.totalInventoryValue.toStringAsFixed(2)}', Icons.currency_rupee, Colors.green),
      _StatCard('Low Stock (≤5)', '${s.lowStockProducts}', Icons.warning_amber_rounded, Colors.orange),
      _StatCard('Out of Stock', '${s.outOfStockProducts}', Icons.remove_shopping_cart, Colors.red),
      _StatCard('Active Brands', '${s.activeBrands}', Icons.branding_watermark, Colors.indigo),
      _StatCard('Brand Sales On', '${s.brandsWithActiveDiscount}', Icons.local_offer, Colors.deepOrange),
      _StatCard('Categories', '${s.activeCategories}', Icons.category, Colors.teal),
    ];

    return RefreshIndicator(
      onRefresh: _load,
      child: GridView.builder(
        padding: const EdgeInsets.all(16),
        gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
          maxCrossAxisExtent: 260,
          mainAxisSpacing: 12,
          crossAxisSpacing: 12,
          childAspectRatio: 1.5,
        ),
        itemCount: cards.length,
        itemBuilder: (_, i) => cards[i],
      ),
    );
  }
}

class _StatCard extends StatelessWidget {
  const _StatCard(this.label, this.value, this.icon, this.color);

  final String label;
  final String value;
  final IconData icon;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Icon(icon, color: color, size: 28),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(value, style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
                Text(label, style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
