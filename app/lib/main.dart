import 'package:flutter/material.dart';

import 'config/app_config.dart';
import 'models/models.dart';
import 'screens/admin/admin_shell.dart';
import 'screens/client/client_catalog_screen.dart';
import 'screens/login_screen.dart';
import 'security/aes_gcm_crypto.dart';
import 'security/encrypted_api_client.dart';
import 'security/token_storage.dart';
import 'services/api_service.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const BarcodeShopApp());
}

class BarcodeShopApp extends StatefulWidget {
  const BarcodeShopApp({super.key});

  @override
  State<BarcodeShopApp> createState() => _BarcodeShopAppState();
}

class _BarcodeShopAppState extends State<BarcodeShopApp> {
  ApiService? _apiService;
  String? _configError;
  UserProfile? _currentUser;
  bool _bootstrapping = true;

  @override
  void initState() {
    super.initState();
    _init();
  }

  Future<void> _init() async {
    try {
      AppConfig.assertConfigured();
      final crypto = AesGcmCrypto(
        keyId: AppConfig.aesKeyId,
        keyBase64: AppConfig.aesKeyBase64,
      );
      final tokenStorage = TokenStorage();
      final client = EncryptedApiClient(
        baseUrl: AppConfig.normalizedBaseUrl,
        crypto: crypto,
        tokenStorage: tokenStorage,
      );
      final service = ApiService(client: client, tokenStorage: tokenStorage);
      final restored = await service.tryRestoreSession();
      if (!mounted) return;
      setState(() {
        _apiService = service;
        _currentUser = restored;
        _bootstrapping = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _configError = e.toString();
        _bootstrapping = false;
      });
    }
  }

  Future<void> _handleLogout() async {
    await _apiService?.logout();
    if (!mounted) return;
    setState(() => _currentUser = null);
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Barcode Shop',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        useMaterial3: true,
        colorSchemeSeed: const Color(0xFF1E56A0),
        brightness: Brightness.light,
        inputDecorationTheme: const InputDecorationTheme(
          border: OutlineInputBorder(),
          filled: true,
        ),
      ),
      home: _buildHome(),
    );
  }

  Widget _buildHome() {
    if (_bootstrapping) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    if (_configError != null || _apiService == null) {
      return Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(Icons.security_rounded, size: 56, color: Colors.redAccent),
                const SizedBox(height: 16),
                const Text(
                  'Encryption Configuration Required',
                  style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 8),
                Text(_configError ?? 'Missing API configuration', textAlign: TextAlign.center),
              ],
            ),
          ),
        ),
      );
    }
    if (_currentUser == null) {
      return LoginScreen(
        apiService: _apiService!,
        onAuthenticated: (user) => setState(() => _currentUser = user),
      );
    }
    if (_currentUser!.isAdmin) {
      return AdminShell(
        apiService: _apiService!,
        user: _currentUser!,
        onLogout: _handleLogout,
      );
    }
    return ClientCatalogScreen(
      apiService: _apiService!,
      user: _currentUser!,
      onLogout: _handleLogout,
    );
  }
}
