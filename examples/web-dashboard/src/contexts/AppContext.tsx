import { createContext, useContext, useState, useEffect, ReactNode } from 'react';
import { rateLimiterApi, SystemMetrics } from '@/services/rateLimiterApi';
import { useQueryClient } from '@tanstack/react-query';
import { useLocation } from '@/lib/router';

interface AppState {
  realtimeMetrics: SystemMetrics | null;
  userPreferences: {
    theme: 'light' | 'dark' | 'system';
    defaultTimeRange: string;
    autoRefresh: boolean;
  };
  isConnected: boolean;
}

interface AppContextType extends AppState {
  signedIn: boolean;
  signIn: (password: string) => Promise<void>;
  signOut: () => void;
  updatePreferences: (prefs: Partial<AppState['userPreferences']>) => void;
  refreshData: () => void;
}

const AppContext = createContext<AppContextType | undefined>(undefined);

export function AppProvider({ children }: { children: ReactNode }) {
  const [signedIn, setSignedIn] = useState(rateLimiterApi.signedIn);
  const queryClient = useQueryClient();
  const { pathname } = useLocation();
  const monitor = signedIn || pathname === '/adaptive';
  const [realtimeMetrics, setRealtimeMetrics] = useState<AppState['realtimeMetrics']>(null);
  const [userPreferences, setUserPreferences] = useState<AppState['userPreferences']>({
    theme: 'light',
    defaultTimeRange: '24h',
    autoRefresh: true,
  });
  const [isConnected, setIsConnected] = useState(false);

  // Load preferences from localStorage
  useEffect(() => {
    const savedPrefs = localStorage.getItem('appPreferences');
    if (savedPrefs) {
      try {
        setUserPreferences(JSON.parse(savedPrefs));
      } catch (e) {
        console.error('Failed to load preferences:', e);
      }
    }
  }, []);

  // Save preferences to localStorage
  useEffect(() => {
    localStorage.setItem('appPreferences', JSON.stringify(userPreferences));
  }, [userPreferences]);

  // Poll metrics for real-time updates
  useEffect(() => {
    if (!monitor || !userPreferences.autoRefresh) {
      setIsConnected(false);
      return;
    }

    let current = true;
    const fetchMetrics = async () => {
      try {
        const metrics = await rateLimiterApi.getMetrics();
        if (!current) return;
        setRealtimeMetrics(metrics);
        setIsConnected(true);
      } catch (error) {
        if (!current) return;
        console.error('Failed to fetch metrics:', error);
        setIsConnected(false);
      }
    };

    // Initial fetch
    fetchMetrics();

    // Poll every 5 seconds
    const intervalId = setInterval(fetchMetrics, 5000);

    return () => {
      current = false;
      if (intervalId) {
        clearInterval(intervalId);
      }
    };
  }, [monitor, userPreferences.autoRefresh, signedIn]);

  const updatePreferences = (prefs: Partial<AppState['userPreferences']>) => {
    setUserPreferences((prev) => ({ ...prev, ...prefs }));
  };

  const refreshData = () => {
    // Trigger a manual refresh of all data
    window.location.reload();
  };

  return (
    <AppContext.Provider
      value={{
        signedIn,
        signIn: async password => {
          await rateLimiterApi.signIn(password);
          setSignedIn(true);
        },
        signOut: () => {
          rateLimiterApi.signOut();
          setSignedIn(false);
          setRealtimeMetrics(null);
          setIsConnected(false);
          queryClient.clear();
        },
        realtimeMetrics,
        userPreferences,
        isConnected,
        updatePreferences,
        refreshData,
      }}
    >
      {children}
    </AppContext.Provider>
  );
}

export function useApp() {
  const context = useContext(AppContext);
  if (!context) {
    throw new Error('useApp must be used within AppProvider');
  }
  return context;
}
