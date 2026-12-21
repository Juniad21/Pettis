'use client';

import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api, clearToken, getToken, setToken } from '@/lib/api';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  // user.role is "OWNER", "VET", "PROVIDER" or "VOLUNTEER" (from /api/auth/me, login and register);
  // user.providerType is VET_CLINIC, GROOMING, TRAINING or TRANSPORT for PROVIDER accounts, otherwise null

  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  // Restore the session on page load
  useEffect(() => {
    let cancelled = false;
    async function restore() {
      if (!getToken()) {
        setLoading(false);
        return;
      }
      try {
        const me = await api('/api/auth/me');
        if (!cancelled) setUser(me);
      } catch {
        clearToken();
      } finally {
        if (!cancelled) setLoading(false);
      }
    }
    restore();
    return () => {
      cancelled = true;
    };
  }, []);

  const login = useCallback(async (email, password) => {
    const res = await api('/api/auth/login', { method: 'POST', body: { email, password }, auth: false });
    setToken(res.token);
    setUser(res.user);
  }, []);

  const register = useCallback(async (form) => {
    const res = await api('/api/auth/register', { method: 'POST', body: form, auth: false });
    setToken(res.token);
    setUser(res.user);
  }, []);

  const logout = useCallback(() => {
    clearToken();
    setUser(null);
  }, []);

  /** Saves account settings ({ emailNotifications }) and updates the user everywhere on the page. */
  const saveSettings = useCallback(async (settings) => {
    const me = await api('/api/auth/me/settings', { method: 'PATCH', body: settings });
    setUser(me);
    return me;
  }, []);

  return (
    <AuthContext.Provider
      value={{
        user,
        isVet: user?.role === 'VET',
        isProvider: user?.role === 'PROVIDER',
        isVolunteer: user?.role === 'VOLUNTEER',
        providerType: user?.providerType || null,
        loading,
        login,
        register,
        logout,
        saveSettings,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>');
  return ctx;
}
