import 'package:flutter_secure_storage/flutter_secure_storage.dart';

/// Persists JWT access and refresh tokens sequentially in OS keychain / browser WebCrypto storage.
/// Sequential writes avoid a race condition in `flutter_secure_storage_web` when initializing
/// the WebCrypto encryption key for the first time (which otherwise causes DOM `OperationError`).
class TokenStorage {
  TokenStorage({FlutterSecureStorage? storage})
      : _storage = storage ?? const FlutterSecureStorage();

  static const _accessKey = 'bs_access_token';
  static const _refreshKey = 'bs_refresh_token';

  final FlutterSecureStorage _storage;
  String? _cachedAccess;
  String? _cachedRefresh;

  Future<void> saveTokens({
    required String accessToken,
    required String refreshToken,
  }) async {
    _cachedAccess = accessToken;
    _cachedRefresh = refreshToken;
    // Sequential writes prevent concurrent WebCrypto key initialization races on Flutter Web.
    await _storage.write(key: _accessKey, value: accessToken);
    await _storage.write(key: _refreshKey, value: refreshToken);
  }

  Future<String?> getAccessToken() async {
    if (_cachedAccess != null) return _cachedAccess;
    try {
      _cachedAccess = await _storage.read(key: _accessKey);
      return _cachedAccess;
    } catch (_) {
      await clear();
      return null;
    }
  }

  Future<String?> getRefreshToken() async {
    if (_cachedRefresh != null) return _cachedRefresh;
    try {
      _cachedRefresh = await _storage.read(key: _refreshKey);
      return _cachedRefresh;
    } catch (_) {
      await clear();
      return null;
    }
  }

  Future<void> clear() async {
    _cachedAccess = null;
    _cachedRefresh = null;
    try {
      await _storage.delete(key: _accessKey);
    } catch (_) {}
    try {
      await _storage.delete(key: _refreshKey);
    } catch (_) {}
  }
}
