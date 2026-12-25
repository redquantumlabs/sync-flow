import React, { useEffect } from 'react';
import { Image, StyleSheet, Text, View } from 'react-native';
import { ActivityIndicator } from 'react-native-paper';
import { SafeAreaView } from 'react-native-safe-area-context';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useSyncFlow } from '../hooks/useSyncFlow';
import { useAppTheme } from '../context/ThemeContext';
import type { RootStackParamList } from '../navigation/types';

type Props = NativeStackScreenProps<RootStackParamList, 'Splash'>;

export function SplashScreen({ navigation }: Props) {
  const { initialized, settings } = useSyncFlow();
  const { palette } = useAppTheme();

  useEffect(() => {
    if (!initialized) {
      return;
    }
    const timer = setTimeout(() => {
      if (!settings.onboardingCompleted) {
        navigation.replace('Onboarding');
      } else {
        navigation.replace('MainTabs');
      }
    }, 350);
    return () => clearTimeout(timer);
  }, [initialized, navigation, settings.onboardingCompleted]);

  return (
    <SafeAreaView
      style={[styles.container, { backgroundColor: palette.background }]}
    >
      <View style={[styles.logoCard, { borderColor: palette.border }]}>
        <Image
          source={require('../../assets/bootsplash_logo.png')}
          style={styles.logo}
          resizeMode="contain"
        />
      </View>
      <Text style={[styles.title, { color: palette.textPrimary }]}>SyncFlow</Text>
      <Text style={[styles.subtitle, { color: palette.textSecondary }]}>
        Automatic Google Drive Backup
      </Text>
      <ActivityIndicator
        size="small"
        color={palette.primary}
        style={styles.loader}
      />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: 24,
  },
  logoCard: {
    width: 104,
    height: 104,
    borderRadius: 28,
    borderWidth: 1,
    backgroundColor: '#0B1026',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 18,
  },
  logo: {
    width: 68,
    height: 68,
  },
  title: {
    fontSize: 28,
    fontWeight: '800',
    letterSpacing: -0.5,
  },
  subtitle: {
    fontSize: 14,
    marginTop: 4,
  },
  loader: {
    marginTop: 28,
  },
});
