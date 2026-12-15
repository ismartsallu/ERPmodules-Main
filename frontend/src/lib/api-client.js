export class HttpError extends Error {
  constructor({ status, statusText = '', error = null, url = '', message }) {
    super(message || `Http failure response for ${url}: ${status} ${statusText}`.trim());
    this.name = 'HttpError';
    this.status = status;
    this.statusText = statusText;
    this.error = error;
    this.url = url;
  }
}

const hooks = {
  getTokens: () => null,
  setTokens: () => {},
  refresh: null,
  logout: () => {},
  navigate: () => {},
};

export function configureHttpAuth(config) {
  Object.assign(hooks, config);
}

const API_BASE = (import.meta.env?.VITE_API_BASE_URL ?? '').replace(/\/+$/, '');

function buildUrl(url, params) {
  const baseUrl = API_BASE && url.startsWith('/') ? API_BASE + url : url;
  if (!params) return baseUrl;
  const sp = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) {
    if (v === undefined || v === null) continue;
    if (Array.isArray(v)) {
      for (const item of v) {
        if (item !== undefined && item !== null) sp.append(k, String(item));
      }
    } else {
      sp.append(k, String(v));
    }
  }
  const qs = sp.toString();
  if (!qs) return baseUrl;
  return baseUrl + (baseUrl.includes('?') ? '&' : '?') + qs;
}

async function rawFetch(method, url, opts = {}) {
  const fullUrl = buildUrl(url, opts.params);
  const headers = new Headers(opts.headers ?? {});
  const isPublicAuth = url.startsWith('/api/auth/') && !url.startsWith('/api/auth/manage/');

  if (!isPublicAuth) {
    const token = hooks.getTokens()?.accessToken;
    if (token) headers.set('Authorization', `Bearer ${token}`);
  }

  let body = opts.body;
  if (body !== undefined && body !== null && !(body instanceof FormData) && !(body instanceof Blob)) {
    if (!headers.has('Content-Type')) headers.set('Content-Type', 'application/json');
    if (typeof body !== 'string') body = JSON.stringify(body);
  } else if (body === null) {
    body = undefined;
  }

  const res = await fetch(fullUrl, { method, headers, body, signal: opts.signal });
  const responseType = opts.responseType ?? 'json';

  if (!res.ok) {
    let errBody = null;
    try {
      if (responseType === 'blob') {
        errBody = await res.blob();
      } else {
        const text = await res.text();
        if (text) {
          try {
            errBody = JSON.parse(text);
          } catch {
            errBody = text;
          }
        }
      }
    } catch {
      errBody = null;
    }
    throw new HttpError({ status: res.status, statusText: res.statusText, error: errBody, url: fullUrl });
  }

  if (responseType === 'blob') return await res.blob();
  if (responseType === 'text') return await res.text();
  if (res.status === 204) return null;
  const text = await res.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return text;
  }
}

let refreshPromise = null;

async function request(method, url, opts = {}) {
  const isPublicAuth = url.startsWith('/api/auth/') && !url.startsWith('/api/auth/manage/');
  try {
    return await rawFetch(method, url, opts);
  } catch (e) {
    if (!(e instanceof HttpError) || isPublicAuth) throw e;
    if (e.status === 403 && e.error?.title === 'MFA setup required') {
      hooks.navigate('/account/security');
      throw e;
    }
    const tokens = hooks.getTokens();
    if (e.status !== 401 || !tokens?.refreshToken || !hooks.refresh) throw e;
    try {
      if (!refreshPromise) {
        refreshPromise = hooks.refresh(tokens.refreshToken).finally(() => {
          refreshPromise = null;
        });
      }
      const nextTokens = await refreshPromise;
      hooks.setTokens(nextTokens);
      return await rawFetch(method, url, opts);
    } catch (err) {
      hooks.logout();
      throw err;
    }
  }
}

export const http = {
  request,
  get: (url, opts) => request('GET', url, opts),
  post: (url, body, opts) => request('POST', url, { ...opts, body }),
  put: (url, body, opts) => request('PUT', url, { ...opts, body }),
  patch: (url, body, opts) => request('PATCH', url, { ...opts, body }),
  delete: (url, opts) => request('DELETE', url, opts),
};
