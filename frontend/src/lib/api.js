import { toast, toastForAction } from '@/lib/toast';

const CONFIGURED_API = process.env.NEXT_PUBLIC_API_URL ?? 'http://localhost:8080';
const LOCAL_HOST = /^(localhost|127\.0\.0\.1|\[::1\])$/i;

/**
 * Where the backend is. A phone that opens the site through a network address or a tunnel cannot reach the backend at
 * "localhost", so it then goes through this site's own address ("" = same origin, see rewrites in next.config.mjs).
 */
function resolveApiUrl() {
  const configured = CONFIGURED_API.replace(/\/+$/, '');
  if (typeof window === 'undefined' || !configured) return configured;
  try {
    const apiIsLocal = LOCAL_HOST.test(new URL(configured).hostname);
    const blocked = window.location.protocol === 'https:' && configured.startsWith('http:');
    return (apiIsLocal && !LOCAL_HOST.test(window.location.hostname)) || blocked ? '' : configured;
  } catch {
    return configured;
  }
}

export const API_URL = resolveApiUrl();
export const TOKEN_KEY = 'pettis_token';

export class ApiError extends Error {
  constructor(message, status, fieldErrors = {}) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

export function getToken() {
  if (typeof window === 'undefined') return null;
  return window.localStorage.getItem(TOKEN_KEY);
}

export function setToken(token) {
  window.localStorage.setItem(TOKEN_KEY, token);
}

export function clearToken() {
  window.localStorage.removeItem(TOKEN_KEY);
}

/**
 * Small fetch wrapper. Adds the JWT, parses JSON, and turns error responses into ApiError.
 * - body: plain object (sent as JSON) or FormData (sent as multipart)
 * - auth: set false for public endpoints
 * - success: text of the toast after a change ('' for none). Without it lib/toast picks the text for the endpoint.
 */
export async function api(path, { method = 'GET', body, auth = true, success } = {}) {
  const headers = {};
  const token = getToken();
  if (auth && token) headers.Authorization = `Bearer ${token}`;

  let payload;
  if (body instanceof FormData) {
    payload = body;
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    payload = JSON.stringify(body);
  }

  let res;
  try {
    res = await fetch(`${API_URL}${path}`, { method, headers, body: payload });
  } catch {
    const message = 'We cannot reach Pettis right now. Check your internet connection and try again.';
    if (method !== 'GET' && typeof window !== 'undefined') toast.error(message);
    throw new ApiError(message, 0);
  }

  // ===== IMPORTANT: an expired login sends the user back to the login page =====
  if (res.status === 401 && auth && token) {
    clearToken();
    if (typeof window !== 'undefined') window.location.href = '/login';
  }

  if (res.ok && method !== 'GET') toastForAction(method, path, success);

  if (res.status === 204) return null;

  const text = await res.text();
  const data = text ? safeJson(text) : null;

  if (!res.ok) {
    throw new ApiError(data?.message || `Request failed (${res.status})`, res.status, data?.fieldErrors || {});
  }
  return data;
}

function safeJson(text) {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}
