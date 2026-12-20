import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

import 'package:barcode_shop_app/security/aes_gcm_crypto.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  String randomKeyBase64() {
    final rng = Random.secure();
    final bytes = Uint8List.fromList(List.generate(32, (_) => rng.nextInt(256)));
    return base64Encode(bytes);
  }

  test('encrypts requests with unique random IV and builds backend-compatible AAD', () async {
    final crypto = AesGcmCrypto(keyId: 'v1', keyBase64: randomKeyBase64());
    final plain = utf8.encode('{"email":"admin@shop.local"}');

    final env1 = await crypto.encryptRequest(method: 'POST', path: '/api/v1/auth/login', plaintext: plain);
    final env2 = await crypto.encryptRequest(method: 'POST', path: '/api/v1/auth/login', plaintext: plain);

    expect(env1.iv, isNot(equals(env2.iv)));
    expect(env1.ciphertext, isNot(equals(env2.ciphertext)));
    expect(base64Decode(env1.iv).length, equals(12));
    expect(base64Decode(env1.nonce).length, equals(16));
    expect(
      utf8.decode(AesGcmCrypto.buildAad(
        method: 'post',
        path: '/api/v1/auth/login',
        status: null,
        timestamp: 12345,
        nonce: 'abc',
        keyId: 'v1',
      )),
      equals('REQ|POST|/api/v1/auth/login|12345|abc|v1'),
    );
    expect(
      utf8.decode(AesGcmCrypto.buildAad(
        method: 'get',
        path: '/api/v1/catalog/products',
        status: 200,
        timestamp: 12345,
        nonce: 'abc',
        keyId: 'v1',
      )),
      equals('RES|GET|/api/v1/catalog/products|200|12345|abc|v1'),
    );
  });

  test('rejects invalid AES key length', () {
    final shortKey = base64Encode(Uint8List(16));
    expect(() => AesGcmCrypto(keyId: 'v1', keyBase64: shortKey), throwsArgumentError);
  });

  test('rejects tampered response ciphertext', () async {
    final key = randomKeyBase64();
    final crypto = AesGcmCrypto(keyId: 'v1', keyBase64: key);
    final env = await crypto.encryptRequest(
      method: 'POST',
      path: '/api/v1/auth/login',
      plaintext: utf8.encode('{}'),
    );
    final raw = base64Decode(env.ciphertext);
    raw[0] ^= 0x01;
    final tampered = EncryptedEnvelope(
      keyId: env.keyId,
      iv: env.iv,
      ciphertext: base64Encode(raw),
      timestamp: env.timestamp,
      nonce: env.nonce,
    );

    expect(
      () => crypto.decryptResponse(
        method: 'POST',
        path: '/api/v1/auth/login',
        status: 200,
        envelope: tampered,
      ),
      throwsA(anything),
    );
  });
}
