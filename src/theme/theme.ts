import { MD3DarkTheme, MD3LightTheme, type MD3Theme } from 'react-native-paper';

export interface SyncFlowPalette {
  background: string;
  surface: string;
  surfaceElevated: string;
  surfaceVariant: string;
  primary: string;
  primaryContainer: string;
  onPrimary: string;
  onPrimaryContainer: string;
  secondary: string;
  secondaryContainer: string;
  textPrimary: string;
  textSecondary: string;
  textMuted: string;
  border: string;
  divider: string;
  success: string;
  successContainer: string;
  warning: string;
  warningContainer: string;
  error: string;
  errorContainer: string;
  info: string;
  infoContainer: string;
  offline: string;
  offlineContainer: string;
}

export const lightPalette: SyncFlowPalette = {
  background: '#F4F7FB',
  surface: '#FFFFFF',
  surfaceElevated: '#FFFFFF',
  surfaceVariant: '#EBF0F8',
  primary: '#2563EB',
  primaryContainer: '#DBEAFE',
  onPrimary: '#FFFFFF',
  onPrimaryContainer: '#1E3A8A',
  secondary: '#0284C7',
  secondaryContainer: '#E0F2FE',
  textPrimary: '#0F172A',
  textSecondary: '#475569',
  textMuted: '#64748B',
  border: '#DCE4F0',
  divider: '#E2E8F0',
  success: '#15803D',
  successContainer: '#DCFCE7',
  warning: '#B45309',
  warningContainer: '#FEF3C7',
  error: '#DC2626',
  errorContainer: '#FEE2E2',
  info: '#0369A1',
  infoContainer: '#E0F2FE',
  offline: '#6D28D9',
  offlineContainer: '#EDE9FE',
};

export const darkPalette: SyncFlowPalette = {
  background: '#080D1F',
  surface: '#111834',
  surfaceElevated: '#172145',
  surfaceVariant: '#1D2954',
  primary: '#38BDF8',
  primaryContainer: '#12365D',
  onPrimary: '#061529',
  onPrimaryContainer: '#E0F2FE',
  secondary: '#60A5FA',
  secondaryContainer: '#172E5B',
  textPrimary: '#F8FAFC',
  textSecondary: '#CBD5E1',
  textMuted: '#94A3B8',
  border: '#24315E',
  divider: '#1E294F',
  success: '#4ADE80',
  successContainer: '#123824',
  warning: '#FBBF24',
  warningContainer: '#3B2A10',
  error: '#F87171',
  errorContainer: '#451A1E',
  info: '#38BDF8',
  infoContainer: '#0F2E4A',
  offline: '#A78BFA',
  offlineContainer: '#2A1D4D',
};

export const lightPaperTheme: MD3Theme = {
  ...MD3LightTheme,
  roundness: 4,
  colors: {
    ...MD3LightTheme.colors,
    primary: lightPalette.primary,
    primaryContainer: lightPalette.primaryContainer,
    onPrimary: lightPalette.onPrimary,
    onPrimaryContainer: lightPalette.onPrimaryContainer,
    secondary: lightPalette.secondary,
    secondaryContainer: lightPalette.secondaryContainer,
    background: lightPalette.background,
    surface: lightPalette.surface,
    surfaceVariant: lightPalette.surfaceVariant,
    onSurface: lightPalette.textPrimary,
    onSurfaceVariant: lightPalette.textSecondary,
    outline: lightPalette.border,
    error: lightPalette.error,
    errorContainer: lightPalette.errorContainer,
    backdrop: 'rgba(15, 23, 42, 0.48)',
    elevation: {
      level0: 'transparent',
      level1: lightPalette.surface,
      level2: lightPalette.surface,
      level3: lightPalette.surfaceElevated,
      level4: lightPalette.surfaceElevated,
      level5: lightPalette.surfaceVariant,
    },
  },
};

export const darkPaperTheme: MD3Theme = {
  ...MD3DarkTheme,
  roundness: 4,
  colors: {
    ...MD3DarkTheme.colors,
    primary: darkPalette.primary,
    primaryContainer: darkPalette.primaryContainer,
    onPrimary: darkPalette.onPrimary,
    onPrimaryContainer: darkPalette.onPrimaryContainer,
    secondary: darkPalette.secondary,
    secondaryContainer: darkPalette.secondaryContainer,
    background: darkPalette.background,
    surface: darkPalette.surface,
    surfaceVariant: darkPalette.surfaceVariant,
    onSurface: darkPalette.textPrimary,
    onSurfaceVariant: darkPalette.textSecondary,
    outline: darkPalette.border,
    error: darkPalette.error,
    errorContainer: darkPalette.errorContainer,
    backdrop: 'rgba(2, 6, 23, 0.72)',
    elevation: {
      level0: 'transparent',
      level1: darkPalette.surface,
      level2: darkPalette.surface,
      level3: darkPalette.surfaceElevated,
      level4: darkPalette.surfaceElevated,
      level5: darkPalette.surfaceVariant,
    },
  },
};
