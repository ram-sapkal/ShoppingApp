export interface EncryptedEnvelope {
  keyId: string;
  iv: string;
  ciphertext: string;
  timestamp: number;
  nonce: string;
}

const IV_BYTES = 12;
const NONCE_BYTES = 16;
const TAG_BYTES = 16;
const KEY_BYTES = 32;

const encoder = new TextEncoder();
const decoder = new TextDecoder();

function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function base64ToBytes(b64: string): Uint8Array {
  const binary = atob(b64.trim());
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

function toArrayBuffer(bytes: Uint8Array): ArrayBuffer {
  return bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;
}

export function buildAad(
  method: string,
  path: string,
  status: number | null,
  timestamp: number,
  nonce: string,
  keyId: string,
): Uint8Array {
  const normalizedMethod = method.toUpperCase();
  const str =
    status === null
      ? `REQ|${normalizedMethod}|${path}|${timestamp}|${nonce}|${keyId}`
      : `RES|${normalizedMethod}|${path}|${status}|${timestamp}|${nonce}|${keyId}`;
  return encoder.encode(str);
}

/**
 * Native Web Crypto AES-256-GCM service byte-for-byte compatible with Java `AesGcmService`.
 * Zero third-party crypto dependencies.
 */
export class AesGcmClient {
  private readonly keyId: string;
  private readonly keyPromise: Promise<CryptoKey>;

  constructor(keyId: string, keyBase64: string) {
    if (!keyBase64 || !keyBase64.trim()) {
      throw new Error('VITE_AES_KEY_BASE64 is missing. Configure it in client-web/.env.local.');
    }
    const rawKey = base64ToBytes(keyBase64);
    if (rawKey.length !== KEY_BYTES) {
      throw new Error(`AES-256 key must be exactly 32 bytes (got ${rawKey.length}).`);
    }
    this.keyId = keyId.trim() || 'v1';
    this.keyPromise = globalThis.crypto.subtle.importKey(
      'raw',
      toArrayBuffer(rawKey),
      { name: 'AES-GCM', length: 256 },
      false,
      ['encrypt', 'decrypt'],
    );
  }

  async encryptRequest(method: string, path: string, plaintext: string): Promise<EncryptedEnvelope> {
    const key = await this.keyPromise;
    const iv = globalThis.crypto.getRandomValues(new Uint8Array(IV_BYTES));
    const nonce = bytesToBase64(globalThis.crypto.getRandomValues(new Uint8Array(NONCE_BYTES)));
    const timestamp = Date.now();
    const aad = buildAad(method, path, null, timestamp, nonce, this.keyId);

    const encrypted = await globalThis.crypto.subtle.encrypt(
      {
        name: 'AES-GCM',
        iv: toArrayBuffer(iv),
        additionalData: toArrayBuffer(aad),
        tagLength: TAG_BYTES * 8,
      },
      key,
      toArrayBuffer(encoder.encode(plaintext)),
    );

    return {
      keyId: this.keyId,
      iv: bytesToBase64(iv),
      ciphertext: bytesToBase64(new Uint8Array(encrypted)),
      timestamp,
      nonce,
    };
  }

  async encryptQueryHeader(method: string, path: string, queryString: string): Promise<string> {
    const env = await this.encryptRequest(method, path, queryString);
    return bytesToBase64(encoder.encode(JSON.stringify(env)));
  }

  async decryptResponse(
    method: string,
    path: string,
    status: number,
    envelope: EncryptedEnvelope,
  ): Promise<string> {
    if (envelope.keyId !== this.keyId) {
      throw new Error(`Unexpected response keyId: ${envelope.keyId}`);
    }
    const key = await this.keyPromise;
    const iv = base64ToBytes(envelope.iv);
    const ciphertext = base64ToBytes(envelope.ciphertext);
    if (iv.length !== IV_BYTES || ciphertext.length < TAG_BYTES) {
      throw new Error('Malformed AES-GCM envelope lengths.');
    }
    const aad = buildAad(method, path, status, envelope.timestamp, envelope.nonce, envelope.keyId);

    const decrypted = await globalThis.crypto.subtle.decrypt(
      {
        name: 'AES-GCM',
        iv: toArrayBuffer(iv),
        additionalData: toArrayBuffer(aad),
        tagLength: TAG_BYTES * 8,
      },
      key,
      toArrayBuffer(ciphertext),
    );
    return decoder.decode(decrypted);
  }
}
