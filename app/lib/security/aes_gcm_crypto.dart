import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

import 'package:cryptography/cryptography.dart';

/// Encrypted JSON envelope matching Java `com.barcodeshop.security.crypto.EncryptedEnvelope`.
class EncryptedEnvelope {
  const EncryptedEnvelope({
    required this.keyId,
    required this.iv,
    required this.ciphertext,
    required this.timestamp,
    required this.nonce,
  });

  final String keyId;
  final String iv;
  final String ciphertext;
  final int timestamp;
  final String nonce;

  Map<String, dynamic> toJson() => {
        'keyId': keyId,
        'iv': iv,
        'ciphertext': ciphertext,
        'timestamp': timestamp,
        'nonce': nonce,
      };

  factory EncryptedEnvelope.fromJson(Map<String, dynamic> json) {
    return EncryptedEnvelope(
      keyId: json['keyId'] as String,
      iv: json['iv'] as String,
      ciphertext: json['ciphertext'] as String,
      timestamp: (json['timestamp'] as num).toInt(),
      nonce: json['nonce'] as String,
    );
  }
}

/// AES-256-GCM service byte-for-byte compatible with the Java Spring Boot backend:
/// - 32-byte key (AES-256)
/// - Fresh random 12-byte IV per message
/// - 128-bit (16-byte) GCM authentication tag appended to ciphertext
/// - AAD:
///   - Request:  `REQ|<METHOD>|<PATH>|<timestamp>|<nonce>|<keyId>`
///   - Response: `RES|<METHOD>|<PATH>|<status>|<timestamp>|<nonce>|<keyId>`
class AesGcmCrypto {
  AesGcmCrypto({
    required String keyId,
    required String keyBase64,
  })  : _keyId = keyId,
        _algorithm = AesGcm.with256bits() {
    final keyBytes = base64Decode(keyBase64.trim());
    if (keyBytes.length != 32) {
      throw ArgumentError('AES-256 key must decode to exactly 32 bytes (got ${keyBytes.length}).');
    }
    _secretKey = SecretKey(keyBytes);
  }

  static const int _ivBytes = 12;
  static const int _nonceBytes = 16;
  static const int _tagBytes = 16;

  final String _keyId;
  final AesGcm _algorithm;
  final Random _random = Random.secure();
  late final SecretKey _secretKey;

  String get keyId => _keyId;

  Future<EncryptedEnvelope> encryptRequest({
    required String method,
    required String path,
    required List<int> plaintext,
  }) async {
    return _encryptInternal(
      method: method,
      path: path,
      status: null,
      plaintext: plaintext,
    );
  }

  Future<String> encryptQueryHeader({
    required String method,
    required String path,
    required String queryString,
  }) async {
    final env = await encryptRequest(
      method: method,
      path: path,
      plaintext: utf8.encode(queryString),
    );
    return base64Encode(utf8.encode(jsonEncode(env.toJson())));
  }

  Future<List<int>> decryptResponse({
    required String method,
    required String path,
    required int status,
    required EncryptedEnvelope envelope,
  }) async {
    if (envelope.keyId != _keyId) {
      throw FormatException('Unexpected response keyId: ${envelope.keyId}');
    }
    final iv = base64Decode(envelope.iv);
    final combined = base64Decode(envelope.ciphertext);
    if (iv.length != _ivBytes || combined.length < _tagBytes) {
      throw const FormatException('Malformed AES-GCM envelope lengths.');
    }

    final cipherBytes = combined.sublist(0, combined.length - _tagBytes);
    final macBytes = combined.sublist(combined.length - _tagBytes);
    final aad = buildAad(
      method: method,
      path: path,
      status: status,
      timestamp: envelope.timestamp,
      nonce: envelope.nonce,
      keyId: envelope.keyId,
    );

    final secretBox = SecretBox(cipherBytes, nonce: iv, mac: Mac(macBytes));
    return _algorithm.decrypt(secretBox, secretKey: _secretKey, aad: aad);
  }

  Future<EncryptedEnvelope> _encryptInternal({
    required String method,
    required String path,
    required int? status,
    required List<int> plaintext,
  }) async {
    final iv = _randomBytes(_ivBytes);
    final nonce = base64Encode(_randomBytes(_nonceBytes));
    final timestamp = DateTime.now().millisecondsSinceEpoch;
    final aad = buildAad(
      method: method,
      path: path,
      status: status,
      timestamp: timestamp,
      nonce: nonce,
      keyId: _keyId,
    );

    final secretBox = await _algorithm.encrypt(
      plaintext,
      secretKey: _secretKey,
      nonce: iv,
      aad: aad,
    );

    final combined = Uint8List(secretBox.cipherText.length + secretBox.mac.bytes.length)
      ..setAll(0, secretBox.cipherText)
      ..setAll(secretBox.cipherText.length, secretBox.mac.bytes);

    return EncryptedEnvelope(
      keyId: _keyId,
      iv: base64Encode(iv),
      ciphertext: base64Encode(combined),
      timestamp: timestamp,
      nonce: nonce,
    );
  }

  static List<int> buildAad({
    required String method,
    required String path,
    required int? status,
    required int timestamp,
    required String nonce,
    required String keyId,
  }) {
    final normalizedMethod = method.toUpperCase();
    final aadStr = status == null
        ? 'REQ|$normalizedMethod|$path|$timestamp|$nonce|$keyId'
        : 'RES|$normalizedMethod|$path|$status|$timestamp|$nonce|$keyId';
    return utf8.encode(aadStr);
  }

  Uint8List _randomBytes(int length) {
    final out = Uint8List(length);
    for (var i = 0; i < length; i++) {
      out[i] = _random.nextInt(256);
    }
    return out;
  }
}
