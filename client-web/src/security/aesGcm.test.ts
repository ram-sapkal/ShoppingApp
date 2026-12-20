import { describe, expect, it } from 'vitest';
import { AesGcmClient, buildAad } from './aesGcm';

function randomKeyBase64(): string {
  const bytes = globalThis.crypto.getRandomValues(new Uint8Array(32));
  let s = '';
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s);
}

describe('AesGcmClient', () => {
  it('generates unique IVs and matches Java AAD format', async () => {
    const client = new AesGcmClient('v1', randomKeyBase64());
    const e1 = await client.encryptRequest('POST', '/api/v1/auth/login', '{"a":1}');
    const e2 = await client.encryptRequest('POST', '/api/v1/auth/login', '{"a":1}');
    expect(e1.iv).not.toBe(e2.iv);
    expect(e1.ciphertext).not.toBe(e2.ciphertext);
    expect(new TextDecoder().decode(buildAad('post', '/api/v1/auth/login', null, 100, 'n', 'v1'))).toBe(
      'REQ|POST|/api/v1/auth/login|100|n|v1',
    );
    expect(new TextDecoder().decode(buildAad('get', '/api/v1/catalog/products', 200, 100, 'n', 'v1'))).toBe(
      'RES|GET|/api/v1/catalog/products|200|100|n|v1',
    );
  });

  it('encrypts and decrypts matching server envelopes and rejects tampering', async () => {
    const keyB64 = randomKeyBase64();
    const client = new AesGcmClient('v1', keyB64);

    // Simulate backend response encryption using WebCrypto with RES AAD
    const rawKey = Uint8Array.from(atob(keyB64), (c) => c.charCodeAt(0));
    const key = await globalThis.crypto.subtle.importKey('raw', rawKey, 'AES-GCM', false, ['encrypt']);
    const iv = globalThis.crypto.getRandomValues(new Uint8Array(12));
    const timestamp = Date.now();
    const nonce = btoa('0123456789abcdef');
    const aad = buildAad('GET', '/api/v1/catalog/products', 200, timestamp, nonce, 'v1');
    const ct = await globalThis.crypto.subtle.encrypt(
      { name: 'AES-GCM', iv, additionalData: aad as BufferSource, tagLength: 128 },
      key,
      new TextEncoder().encode('{"ok":true}'),
    );
    const ctBytes = new Uint8Array(ct);
    const env = {
      keyId: 'v1',
      iv: btoa(String.fromCharCode(...iv)),
      ciphertext: btoa(String.fromCharCode(...ctBytes)),
      timestamp,
      nonce,
    };

    expect(await client.decryptResponse('GET', '/api/v1/catalog/products', 200, env)).toBe('{"ok":true}');

    // Wrong status in AAD must fail
    await expect(client.decryptResponse('GET', '/api/v1/catalog/products', 404, env)).rejects.toThrow();

    // Tampered ciphertext bit must fail
    const bad = new Uint8Array(ctBytes);
    bad[0] ^= 1;
    await expect(
      client.decryptResponse('GET', '/api/v1/catalog/products', 200, {
        ...env,
        ciphertext: btoa(String.fromCharCode(...bad)),
      }),
    ).rejects.toThrow();
  });

  it('rejects invalid key length', () => {
    const shortKey = btoa('0123456789abcdef');
    expect(() => new AesGcmClient('v1', shortKey)).toThrow(/32 bytes/);
  });
});
