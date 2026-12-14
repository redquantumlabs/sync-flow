import React from 'react';
import { StatusBar } from 'react-native';
import { PaperProvider } from 'react-native-paper';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { SyncFlowProvider, useSyncFlowContext } from './src/context/SyncFlowContext';
import { ThemeProvider, useAppTheme } from './src/context/ThemeContext';
import { AppNavigator } from './src/navigation/AppNavigator';

function ThemedRoot() {
  const { settings } = useSyncFlowContext();

  return (
    <ThemeProvider themeMode={settings.themeMode}>
      <ThemedShell />
    </ThemeProvider>
  );
}

function ThemedShell() {
  const { isDark, paperTheme } = useAppTheme();

  return (
    <PaperProvider theme={paperTheme}>
      <StatusBar barStyle={isDark ? 'light-content' : 'dark-content'} />
      <AppNavigator />
    </PaperProvider>
  );
}

export default function App() {
  return (
    <SafeAreaProvider>
      <SyncFlowProvider>
        <ThemedRoot />
      </SyncFlowProvider>
    </SafeAreaProvider>
  );
}
