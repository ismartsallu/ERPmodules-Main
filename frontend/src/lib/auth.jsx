import { useEffect, useState, useSyncExternalStore } from 'react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { configureHttpAuth, http } from './api-client';

const MFA_URL = '/account/security';
const KEY = 'erp.tokens';

let meState = null;
const listeners = new Set();
let navigateFn = null;

function notify() {
  for (const fn of listeners) fn();
}

function readTokens() {
  try {
    return JSON.parse(sessionStorage.getItem(KEY) ?? 'null');
  } catch {
    return null;
  }
}

function writeTokens(t) {
  try {
    t ? sessionStorage.setItem(KEY, JSON.stringify(t)) : sessionStorage.removeItem(KEY);
  } catch {
    /* storage blocked */
  }
}

export const authService = {
  get me() {
    return meState;
  },
  setMe(next) {
    meState = next;
    notify();
  },
  get isLoggedIn() {
    return meState !== null;
  },
  get mfaPending() {
    return !!meState?.mfaRequired && !meState?.mfaEnabled;
  },
  get tokens() {
    return readTokens();
  },
  setTokens(t) {
    writeTokens(t);
  },
  async login(email, password, twoFactorCode) {
    const tokens = await http.post('/api/auth/login', { email, password, twoFactorCode });
    writeTokens(tokens);
    await authService.loadMe();
  },
  /** Restores the session after a page reload; false when there is no valid token. */
  async loadMe() {
    if (!readTokens()) return false;
    try {
      const me = await http.get('/api/platform/me');
      authService.setMe(me);
      return true;
    } catch {
      authService.logout();
      return false;
    }
  },
  refresh(refreshToken) {
    return http.post('/api/auth/refresh', { refreshToken: refreshToken ?? readTokens()?.refreshToken });
  },
  logout() {
    writeTokens(null);
    authService.setMe(null);
    navigateFn?.('/login');
  },
  /** True when the user holds the permission in any scope (menu-level check; the API enforces scope). */
  can(perm) {
    return meState?.grants?.some(g => g.permissionCode === perm || g.permissionCode === 'ALL_PERMISSIONS') ?? false;
  },
  subscribe(listener) {
    listeners.add(listener);
    return () => listeners.delete(listener);
  },
  getSnapshot() {
    return meState;
  },
};

configureHttpAuth({
  getTokens: () => authService.tokens,
  setTokens: t => authService.setTokens(t),
  refresh: rt => authService.refresh(rt),
  logout: () => authService.logout(),
  navigate: url => navigateFn?.(url),
});

export function setAuthNavigator(fn) {
  navigateFn = fn;
}

export function useAuth() {
  const me = useSyncExternalStore(authService.subscribe, authService.getSnapshot, authService.getSnapshot);
  return {
    me,
    isLoggedIn: me !== null,
    mfaPending: !!me?.mfaRequired && !me?.mfaEnabled,
    tokens: authService.tokens,
    login: authService.login,
    loadMe: authService.loadMe,
    logout: authService.logout,
    can: perm => me?.grants?.some(g => g.permissionCode === perm || g.permissionCode === 'ALL_PERMISSIONS') ?? false,
  };
}

export function AuthGuard({ children }) {
  const auth = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [checking, setChecking] = useState(!auth.isLoggedIn);

  useEffect(() => {
    setAuthNavigator(url => navigate(url));
  }, [navigate]);

  useEffect(() => {
    let active = true;
    if (auth.isLoggedIn) {
      setChecking(false);
      return undefined;
    }
    authService.loadMe().then(ok => {
      if (!active) return;
      setChecking(false);
      if (!ok) navigate('/login', { replace: true });
    });
    return () => {
      active = false;
    };
  }, [auth.isLoggedIn, navigate]);

  if (checking) return null;
  if (!auth.isLoggedIn) return <Navigate to="/login" replace />;
  if (auth.mfaPending && !location.pathname.startsWith(MFA_URL)) {
    return <Navigate to={MFA_URL} replace />;
  }
  return children;
}
