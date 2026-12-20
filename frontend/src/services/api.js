/**
 * NyayaSetu — Axios API Client
 * Central HTTP client with Clerk JWT injection and error handling.
 */

import axios from 'axios';

const LOCAL_HOSTS = new Set(['localhost', '127.0.0.1', '::1', '']);

/**
 * Resolves the backend API base URL without falling back to localhost on deployed origins.
 */
export function resolveApiBaseUrl(
  env = import.meta.env,
  hostname = typeof window !== 'undefined' ? window.location.hostname : 'localhost'
) {
  const configured = (env?.VITE_API_BASE_URL || env?.VITE_API_URL || '').trim().replace(/\/+$/, '');
  const isLocalOrigin = LOCAL_HOSTS.has((hostname || '').toLowerCase());
  if (configured) {
    if (!isLocalOrigin && /^https?:\/\/(localhost|127\.0\.0\.1)(:|\/|$)/i.test(configured)) {
      return '';
    }
    return configured;
  }
  return isLocalOrigin ? 'http://localhost:8080/api/v1' : '';
}

const API_BASE_URL = resolveApiBaseUrl();

const apiClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
});

/**
 * Clerk token injector — set by the auth store once Clerk is ready.
 * Call setTokenProvider(getToken) from your auth feature.
 */
let _getToken = null;
export function setTokenProvider(fn) {
  _getToken = fn;
}

// ─── Request interceptor: attach JWT ────────────────────────────────────────
apiClient.interceptors.request.use(async (config) => {
  if (!API_BASE_URL) {
    throw new Error('Service configuration error: VITE_API_BASE_URL is not set for this deployment.');
  }
  const token = await _getToken?.();
  if (!token) throw new Error('Sign in to use this service.');
  config.headers.Authorization = 'Bearer ' + token;
  return config;
});

// ─── Response interceptor: normalize errors ─────────────────────────────────
apiClient.interceptors.response.use(
  (response) => response.data,
  (error) => {
    const status  = error.response?.status;
    const message = error.response?.data?.message || error.response?.data?.error ||
      (typeof error.response?.data === 'string' ? error.response.data : error.message);

    // Construct a normalized error
    const normalized = {
      status,
      message,
      code: error.response?.data?.code || 'UNKNOWN_ERROR',
      raw:  error,
    };

    if (status === 401) {
      normalized.message = 'The request could not be authenticated. Please retry or sign in again.';
    }

    if (status === 403) {
      normalized.message = 'You do not have permission to perform this action.';
    }

    return Promise.reject(normalized);
  }
);

export default apiClient;
