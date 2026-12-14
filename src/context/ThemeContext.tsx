import React, { createContext, useContext, useMemo } from 'react';
import { useColorScheme } from 'react-native';
import type { MD3Theme } from 'react-native-paper';
import {
  darkPalette,
  darkPaperTheme,
  lightPalette,
  lightPaperTheme,
  type SyncFlowPalette,
} from '../theme/theme';
import type { ThemeMode } from '../types/syncflow';

interface ThemeContextValue {
  isDark: boolean;
  themeMode: ThemeMode;
  palette: SyncFlowPalette;
  paperTheme: MD3Theme;
}

const ThemeContext = createContext<ThemeContextValue>({
  isDark: false,
  themeMode: 'system',
  palette: lightPalette,
  paperTheme: lightPaperTheme,
});

export function ThemeProvider({
  themeMode,
  children,
}: {
  themeMode: ThemeMode;
  children: React.ReactNode;
}) {
  const systemScheme = useColorScheme();
  const isDark =
    themeMode === 'dark' || (themeMode === 'system' && systemScheme === 'dark');

  const value = useMemo<ThemeContextValue>(
    () => ({
      isDark,
      themeMode,
      palette: isDark ? darkPalette : lightPalette,
      paperTheme: isDark ? darkPaperTheme : lightPaperTheme,
    }),
    [isDark, themeMode],
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useAppTheme(): ThemeContextValue {
  return useContext(ThemeContext);
}
