import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { apiClient, setAccessToken } from '../services/apiClient';
import { ApiResponse, AuthResponse, AuthUser } from '../types/api';

interface AuthContextValue {
  user: AuthUser | null;
  loading: boolean;
  isAdmin: boolean;
  setSession: (auth: AuthResponse) => void;
  refreshUser: () => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue>({
  user: null,
  loading: true,
  isAdmin: false,
  setSession: () => {},
  refreshUser: async () => {},
  logout: async () => {},
});

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<AuthUser | null>(null);
  const [loading, setLoading] = useState(true);

  const applyTheme = (theme?: string) => {
    if (theme === 'dark') {
      document.documentElement.classList.add('dark');
    } else {
      document.documentElement.classList.remove('dark');
    }
  };

  const setSession = useCallback((auth: AuthResponse) => {
    if (auth.accessToken && auth.user) {
      setAccessToken(auth.accessToken);
      setUser(auth.user);
      applyTheme(auth.user.themePreference);
    }
  }, []);

  const refreshUser = useCallback(async () => {
    try {
      const res = await apiClient.get<ApiResponse<AuthUser>>('/users/me');
      if (res.data.success && res.data.data) {
        setUser(res.data.data);
        applyTheme(res.data.data.themePreference);
      }
    } catch {
      // Ignore if unauthenticated
    }
  }, []);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const res = await apiClient.post<ApiResponse<AuthResponse>>('/auth/refresh', {});
        if (active && res.data?.data?.accessToken && res.data.data.user) {
          setAccessToken(res.data.data.accessToken);
          setUser(res.data.data.user);
          applyTheme(res.data.data.user.themePreference);
        }
      } catch {
        setAccessToken(null);
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const logout = useCallback(async () => {
    try {
      await apiClient.post('/auth/logout');
    } finally {
      setAccessToken(null);
      setUser(null);
      queryClient.clear();
      applyTheme('light');
    }
  }, [queryClient]);

  const isAdmin = !!user?.roles?.includes('ROLE_ADMIN');

  return (
    <AuthContext.Provider value={{ user, loading, isAdmin, setSession, refreshUser, logout }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => useContext(AuthContext);
