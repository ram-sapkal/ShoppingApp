import 'dart:convert';

import 'package:http/http.dart' as http;

import 'aes_gcm_crypto.dart';
import 'token_storage.dart';

class ApiException implements Exception {
  ApiException({
    required this.statusCode,
    required this.code,
    required this.message,
    this.details,
  });

  final int statusCode;
  final String code;
  final String message;
  final Map<String, dynamic>? details;

  @override
  String toString() => message;
}

/// HTTP client that transparently AES-256-GCM encrypts every request body & query string
/// and decrypts every response (including errors). Automatically refreshes expired JWT once.
class EncryptedApiClient {
  EncryptedApiClient({
    required String baseUrl,
    required AesGcmCrypto crypto,
    required TokenStorage tokenStorage,
    http.Client? httpClient,
  })  : _baseUrl = baseUrl.endsWith('/') ? baseUrl.substring(0, baseUrl.length - 1) : baseUrl,
        _crypto = crypto,
        _tokenStorage = tokenStorage,
        _http = httpClient ?? http.Client();

  static const _encryptedQueryHeader = 'X-Encrypted-Query';

  final String _baseUrl;
  final AesGcmCrypto _crypto;
  final TokenStorage _tokenStorage;
  final http.Client _http;
  Future<bool>? _refreshInFlight;

  Future<dynamic> get(
    String path, {
    Map<String, String>? query,
    bool auth = true,
  }) =>
      _send(method: 'GET', path: path, query: query, auth: auth);

  Future<dynamic> post(
    String path, {
    Map<String, dynamic>? body,
    bool auth = true,
  }) =>
      _send(method: 'POST', path: path, body: body ?? const {}, auth: auth);

  Future<dynamic> put(
    String path, {
    Map<String, dynamic>? body,
    bool auth = true,
  }) =>
      _send(method: 'PUT', path: path, body: body ?? const {}, auth: auth);

  Future<dynamic> patch(
    String path, {
    Map<String, dynamic>? body,
    bool auth = true,
  }) =>
      _send(method: 'PATCH', path: path, body: body ?? const {}, auth: auth);

  Future<dynamic> delete(
    String path, {
    Map<String, String>? query,
    bool auth = true,
  }) =>
      _send(method: 'DELETE', path: path, query: query, auth: auth);

  Future<dynamic> _send({
    required String method,
    required String path,
    Map<String, String>? query,
    Map<String, dynamic>? body,
    required bool auth,
    bool isRetry = false,
  }) async {
    final uri = Uri.parse('$_baseUrl$path');
    final headers = <String, String>{
      'Accept': 'application/json',
    };

    if (auth) {
      final token = await _tokenStorage.getAccessToken();
      if (token != null && token.isNotEmpty) {
        headers['Authorization'] = 'Bearer $token';
      }
    }

    // Never place plaintext query params in the URL — encrypt into X-Encrypted-Query
    if (query != null && query.isNotEmpty) {
      final qs = query.entries
          .where((e) => e.value.isNotEmpty)
          .map((e) => '${Uri.encodeQueryComponent(e.key)}=${Uri.encodeQueryComponent(e.value)}')
          .join('&');
      if (qs.isNotEmpty) {
        headers[_encryptedQueryHeader] = await _crypto.encryptQueryHeader(
          method: method,
          path: path,
          queryString: qs,
        );
      }
    }

    String? encodedBody;
    if (method == 'POST' || method == 'PUT' || method == 'PATCH') {
      headers['Content-Type'] = 'application/json';
      final plainBytes = utf8.encode(jsonEncode(body ?? const <String, dynamic>{}));
      final envelope = await _crypto.encryptRequest(
        method: method,
        path: path,
        plaintext: plainBytes,
      );
      encodedBody = jsonEncode(envelope.toJson());
    }

    final http.Response response;
    switch (method) {
      case 'GET':
        response = await _http.get(uri, headers: headers);
        break;
      case 'POST':
        response = await _http.post(uri, headers: headers, body: encodedBody);
        break;
      case 'PUT':
        response = await _http.put(uri, headers: headers, body: encodedBody);
        break;
      case 'PATCH':
        response = await _http.patch(uri, headers: headers, body: encodedBody);
        break;
      case 'DELETE':
        response = await _http.delete(uri, headers: headers);
        break;
      default:
        throw UnsupportedError('Unsupported HTTP method: $method');
    }

    // Retry once on 401 by rotating refresh token
    if (response.statusCode == 401 && auth && !isRetry && path != '/api/v1/auth/refresh') {
      final refreshed = await _tryRefreshToken();
      if (refreshed) {
        return _send(
          method: method,
          path: path,
          query: query,
          body: body,
          auth: auth,
          isRetry: true,
        );
      }
    }

    final dynamic decoded = await _decryptBody(method, path, response);
    if (response.statusCode >= 200 && response.statusCode < 300) {
      return decoded;
    }

    if (decoded is Map<String, dynamic> && decoded['error'] is Map<String, dynamic>) {
      final err = decoded['error'] as Map<String, dynamic>;
      throw ApiException(
        statusCode: response.statusCode,
        code: (err['code'] as String?) ?? 'ERROR',
        message: (err['message'] as String?) ?? 'Request failed (${response.statusCode}).',
        details: err['details'] is Map<String, dynamic> ? err['details'] as Map<String, dynamic> : null,
      );
    }

    throw ApiException(
      statusCode: response.statusCode,
      code: 'HTTP_${response.statusCode}',
      message: 'Request failed with status ${response.statusCode}.',
    );
  }

  Future<dynamic> _decryptBody(String method, String path, http.Response response) async {
    if (response.body.isEmpty) {
      return <String, dynamic>{};
    }
    try {
      final envMap = jsonDecode(response.body) as Map<String, dynamic>;
      final env = EncryptedEnvelope.fromJson(envMap);
      final plainBytes = await _crypto.decryptResponse(
        method: method,
        path: path,
        status: response.statusCode,
        envelope: env,
      );
      final plainText = utf8.decode(plainBytes);
      return plainText.isEmpty ? <String, dynamic>{} : jsonDecode(plainText);
    } catch (e) {
      throw ApiException(
        statusCode: response.statusCode,
        code: 'DECRYPT_ERROR',
        message: 'Unable to decrypt server response. Check AES_KEY_BASE64 and AES_KEY_ID.',
      );
    }
  }

  Future<bool> _tryRefreshToken() {
    _refreshInFlight ??= _doRefresh().whenComplete(() => _refreshInFlight = null);
    return _refreshInFlight!;
  }

  Future<bool> _doRefresh() async {
    final refreshToken = await _tokenStorage.getRefreshToken();
    if (refreshToken == null || refreshToken.isEmpty) {
      return false;
    }
    try {
      final data = await _send(
        method: 'POST',
        path: '/api/v1/auth/refresh',
        body: {'refreshToken': refreshToken},
        auth: false,
        isRetry: true,
      ) as Map<String, dynamic>;
      final newAccess = data['accessToken'] as String?;
      final newRefresh = data['refreshToken'] as String?;
      if (newAccess == null || newRefresh == null) {
        return false;
      }
      await _tokenStorage.saveTokens(accessToken: newAccess, refreshToken: newRefresh);
      return true;
    } catch (_) {
      await _tokenStorage.clear();
      return false;
    }
  }
}
