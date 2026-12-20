import { AesGcmClient, EncryptedEnvelope } from '../security/aesGcm';
import type { ApiErrorBody, TokenResponse } from '../types/api';

const ACCESS_TOKEN_KEY = 'bs_client_access_token';
const REFRESH_TOKEN_KEY = 'bs_client_refresh_token';
const ENCRYPTED_QUERY_HEADER = 'X-Encrypted-Query';

export class ApiClientError extends Error {
  readonly statusCode: number;
  readonly code: string;
  readonly details?: Record<string, string> | null;

  constructor(statusCode: number, code: string, message: string, details?: Record<string, string> | null) {
    super(message);
    this.statusCode = statusCode;
    this.code = code;
    this.details = details;
  }
}

export const tokenStore = {
  getAccess(): string | null {
    return sessionStorage.getItem(ACCESS_TOKEN_KEY);
  },
  getRefresh(): string | null {
    return sessionStorage.getItem(REFRESH_TOKEN_KEY);
  },
  save(access: string, refresh: string) {
    sessionStorage.setItem(ACCESS_TOKEN_KEY, access);
    sessionStorage.setItem(REFRESH_TOKEN_KEY, refresh);
  },
  clear() {
    sessionStorage.removeItem(ACCESS_TOKEN_KEY);
    sessionStorage.removeItem(REFRESH_TOKEN_KEY);
  },
};

const apiBaseUrl = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '');
const aesKeyId = import.meta.env.VITE_AES_KEY_ID || 'v1';
const aesKeyBase64 = import.meta.env.VITE_AES_KEY_BASE64 || '';

let cryptoInstance: AesGcmClient | null = null;
let cryptoInitError: string | null = null;

export function getCryptoInitError(): string | null {
  if (!cryptoInstance && !cryptoInitError) {
    try {
      cryptoInstance = new AesGcmClient(aesKeyId, aesKeyBase64);
    } catch (e) {
      cryptoInitError = e instanceof Error ? e.message : 'Invalid AES configuration.';
    }
  }
  return cryptoInitError;
}

function requireCrypto(): AesGcmClient {
  const err = getCryptoInitError();
  if (err || !cryptoInstance) {
    throw new ApiClientError(0, 'CRYPTO_CONFIG_ERROR', err || 'AES key is not configured.');
  }
  return cryptoInstance;
}

let refreshPromise: Promise<boolean> | null = null;

async function tryRefreshTokens(): Promise<boolean> {
  if (refreshPromise) return refreshPromise;
  refreshPromise = (async () => {
    const refreshToken = tokenStore.getRefresh();
    if (!refreshToken) return false;
    try {
      const data = await request<TokenResponse>('POST', '/api/v1/auth/refresh', {
        body: { refreshToken },
        auth: false,
        isRetry: true,
      });
      tokenStore.save(data.accessToken, data.refreshToken);
      return true;
    } catch {
      tokenStore.clear();
      return false;
    } finally {
      refreshPromise = null;
    }
  })();
  return refreshPromise;
}

export interface RequestOptions {
  query?: Record<string, string | number | boolean | undefined | null>;
  body?: unknown;
  auth?: boolean;
  isRetry?: boolean;
}

export async function request<T>(
  method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const crypto = requireCrypto();
  const { query, body, auth = true, isRetry = false } = options;

  const headers: Record<string, string> = {
    Accept: 'application/json',
  };

  if (auth) {
    const token = tokenStore.getAccess();
    if (token) headers.Authorization = `Bearer ${token}`;
  }

  // Encrypt query string into X-Encrypted-Query (never expose plaintext query params in URL)
  if (query) {
    const params = new URLSearchParams();
    for (const [k, v] of Object.entries(query)) {
      if (v !== undefined && v !== null && String(v).trim() !== '') {
        params.append(k, String(v));
      }
    }
    const qs = params.toString();
    if (qs.length > 0) {
      headers[ENCRYPTED_QUERY_HEADER] = await crypto.encryptQueryHeader(method, path, qs);
    }
  }

  let fetchBody: string | undefined;
  if (method === 'POST' || method === 'PUT' || method === 'PATCH') {
    headers['Content-Type'] = 'application/json';
    const env = await crypto.encryptRequest(method, path, JSON.stringify(body ?? {}));
    fetchBody = JSON.stringify(env);
  }

  const response = await fetch(`${apiBaseUrl}${path}`, {
    method,
    headers,
    body: fetchBody,
  });

  if (response.status === 401 && auth && !isRetry && path !== '/api/v1/auth/refresh') {
    const ok = await tryRefreshTokens();
    if (ok) {
      return request<T>(method, path, { ...options, isRetry: true });
    }
  }

  const rawText = await response.text();
  let decryptedText = '';
  if (rawText) {
    try {
      const env = JSON.parse(rawText) as EncryptedEnvelope;
      decryptedText = await crypto.decryptResponse(method, path, response.status, env);
    } catch {
      throw new ApiClientError(
        response.status,
        'DECRYPT_ERROR',
        'Unable to decrypt server response. Check VITE_AES_KEY_BASE64 and VITE_AES_KEY_ID.',
      );
    }
  }

  let parsed: unknown = {};
  if (decryptedText) {
    try {
      parsed = JSON.parse(decryptedText);
    } catch {
      if (!response.ok) {
        throw new ApiClientError(response.status, `HTTP_${response.status}`, decryptedText);
      }
      parsed = { message: decryptedText };
    }
  }

  if (response.ok) {
    return parsed as T;
  }

  const maybeErr = parsed as Partial<ApiErrorBody>;
  if (maybeErr?.error?.message) {
    throw new ApiClientError(
      response.status,
      maybeErr.error.code || 'ERROR',
      maybeErr.error.message,
      maybeErr.error.details,
    );
  }
  throw new ApiClientError(response.status, `HTTP_${response.status}`, `Request failed (${response.status}).`);
}
