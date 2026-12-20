import 'package:flutter/material.dart';

import '../../models/models.dart';
import '../../services/api_service.dart';
import '../client/client_catalog_screen.dart';
import 'admin_brands_screen.dart';
import 'admin_categories_screen.dart';
import 'admin_dashboard_screen.dart';
import 'admin_products_screen.dart';

class AdminShell extends StatefulWidget {
  const AdminShell({
    super.key,
    required this.apiService,
    required this.user,
    required this.onLogout,
  });

  final ApiService apiService;
  final UserProfile user;
  final VoidCallback onLogout;

  @override
  State<AdminShell> createState() => _AdminShellState();
}

class _AdminShellState extends State<AdminShell> {
  int _index = 0;

  @override
  Widget build(BuildContext context) {
    final screens = [
      AdminDashboardScreen(apiService: widget.apiService),
      AdminProductsScreen(apiService: widget.apiService),
      AdminBrandsScreen(apiService: widget.apiService),
      AdminCategoriesScreen(apiService: widget.apiService),
    ];

    final titles = [
      'Admin Dashboard',
      'Products & Stock',
      'Brands & Discounts',
      'Categories',
    ];

    return Scaffold(
      appBar: AppBar(
        title: Text(titles[_index]),
        actions: [
          IconButton(
            tooltip: 'Preview Client Storefront',
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute(
                builder: (_) => ClientCatalogScreen(
                  apiService: widget.apiService,
                  user: widget.user,
                  onLogout: () {
                    Navigator.of(context).popUntil((r) => r.isFirst);
                    widget.onLogout();
                  },
                ),
              ),
            ),
            icon: const Icon(Icons.storefront_outlined),
          ),
          IconButton(
            tooltip: 'Logout',
            onPressed: widget.onLogout,
            icon: const Icon(Icons.logout_rounded),
          ),
        ],
      ),
      body: screens[_index],
      bottomNavigationBar: NavigationBar(
        selectedIndex: _index,
        onDestinationSelected: (i) => setState(() => _index = i),
        destinations: const [
          NavigationDestination(
            icon: Icon(Icons.dashboard_outlined),
            selectedIcon: Icon(Icons.dashboard),
            label: 'Dashboard',
          ),
          NavigationDestination(
            icon: Icon(Icons.inventory_2_outlined),
            selectedIcon: Icon(Icons.inventory_2),
            label: 'Products',
          ),
          NavigationDestination(
            icon: Icon(Icons.local_offer_outlined),
            selectedIcon: Icon(Icons.local_offer),
            label: 'Brands',
          ),
          NavigationDestination(
            icon: Icon(Icons.category_outlined),
            selectedIcon: Icon(Icons.category),
            label: 'Categories',
          ),
        ],
      ),
    );
  }
}
