import React from 'react';
import { createBottomTabNavigator } from '@react-navigation/bottom-tabs';
import {
  DarkTheme as NavDarkTheme,
  DefaultTheme as NavLightTheme,
  NavigationContainer,
} from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import { useAppTheme } from '../context/ThemeContext';
import { AccountSettingsScreen } from '../screens/AccountSettingsScreen';
import { FailedUploadsScreen } from '../screens/FailedUploadsScreen';
import { FolderMappingScreen } from '../screens/FolderMappingScreen';
import { GoogleDriveConnectionScreen } from '../screens/GoogleDriveConnectionScreen';
import { GoogleDriveDestinationScreen } from '../screens/GoogleDriveDestinationScreen';
import { HomeDashboardScreen } from '../screens/HomeDashboardScreen';
import { LocalFolderSelectionScreen } from '../screens/LocalFolderSelectionScreen';
import { OnboardingScreen } from '../screens/OnboardingScreen';
import { SplashScreen } from '../screens/SplashScreen';
import { SynchronizationSettingsScreen } from '../screens/SynchronizationSettingsScreen';
import { UploadActivityScreen } from '../screens/UploadActivityScreen';
import type { MainTabParamList, RootStackParamList } from './types';

const Stack = createNativeStackNavigator<RootStackParamList>();
const Tab = createBottomTabNavigator<MainTabParamList>();

function getTabIconName(routeName: keyof MainTabParamList): string {
  switch (routeName) {
    case 'HomeDashboard':
      return 'view-dashboard-outline';
    case 'FolderMapping':
      return 'folder-sync-outline';
    case 'UploadActivity':
      return 'cloud-upload-outline';
    case 'SynchronizationSettings':
      return 'tune-variant';
  }
}

function renderTabIcon(
  routeName: keyof MainTabParamList,
  color: string,
  size: number,
) {
  return <Icon name={getTabIconName(routeName)} size={size} color={color} />;
}

function MainTabs() {
  const { palette } = useAppTheme();
  const insets = useSafeAreaInsets();

  return (
    <Tab.Navigator
      screenOptions={({ route }) => ({
        headerStyle: { backgroundColor: palette.surface },
        headerTintColor: palette.textPrimary,
        headerShadowVisible: false,
        tabBarStyle: {
          backgroundColor: palette.surface,
          borderTopColor: palette.border,
          height: 62 + insets.bottom,
          paddingBottom: insets.bottom > 0 ? insets.bottom + 4 : 8,
          paddingTop: 6,
        },
        tabBarActiveTintColor: palette.primary,
        tabBarInactiveTintColor: palette.textMuted,
        tabBarIcon: ({ color, size }) => renderTabIcon(route.name, color, size),
      })}
    >
      <Tab.Screen
        name="HomeDashboard"
        component={HomeDashboardScreen}
        options={{ title: 'SyncFlow', tabBarLabel: 'Dashboard' }}
      />
      <Tab.Screen
        name="FolderMapping"
        component={FolderMappingScreen}
        options={{ title: 'Folder Mappings', tabBarLabel: 'Folders' }}
      />
      <Tab.Screen
        name="UploadActivity"
        component={UploadActivityScreen}
        options={{ title: 'Upload Activity', tabBarLabel: 'Activity' }}
      />
      <Tab.Screen
        name="SynchronizationSettings"
        component={SynchronizationSettingsScreen}
        options={{ title: 'Sync Settings', tabBarLabel: 'Settings' }}
      />
    </Tab.Navigator>
  );
}

export function AppNavigator() {
  const { isDark, palette } = useAppTheme();
  const baseNavTheme = isDark ? NavDarkTheme : NavLightTheme;

  const navTheme = {
    ...baseNavTheme,
    colors: {
      ...baseNavTheme.colors,
      primary: palette.primary,
      background: palette.background,
      card: palette.surface,
      text: palette.textPrimary,
      border: palette.border,
      notification: palette.primary,
    },
  };

  return (
    <NavigationContainer theme={navTheme}>
      <Stack.Navigator
        initialRouteName="Splash"
        screenOptions={{
          headerStyle: { backgroundColor: palette.surface },
          headerTintColor: palette.textPrimary,
          headerShadowVisible: false,
          contentStyle: { backgroundColor: palette.background },
        }}
      >
        <Stack.Screen
          name="Splash"
          component={SplashScreen}
          options={{ headerShown: false }}
        />
        <Stack.Screen
          name="Onboarding"
          component={OnboardingScreen}
          options={{ headerShown: false }}
        />
        <Stack.Screen
          name="MainTabs"
          component={MainTabs}
          options={{ headerShown: false }}
        />
        <Stack.Screen
          name="GoogleDriveConnection"
          component={GoogleDriveConnectionScreen}
          options={{ title: 'Google Drive Connection' }}
        />
        <Stack.Screen
          name="LocalFolderSelection"
          component={LocalFolderSelectionScreen}
          options={{ title: 'Select Local Folders' }}
        />
        <Stack.Screen
          name="GoogleDriveDestination"
          component={GoogleDriveDestinationScreen}
          options={{ title: 'Drive Destination' }}
        />
        <Stack.Screen
          name="FailedUploads"
          component={FailedUploadsScreen}
          options={{ title: 'Failed Uploads' }}
        />
        <Stack.Screen
          name="AccountSettings"
          component={AccountSettingsScreen}
          options={{ title: 'Account Settings' }}
        />
      </Stack.Navigator>
    </NavigationContainer>
  );
}
