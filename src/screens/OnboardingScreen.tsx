import React, { useState } from 'react';
import { Image, ScrollView, StyleSheet, Text, View } from 'react-native';
import { Button } from 'react-native-paper';
import { SafeAreaView } from 'react-native-safe-area-context';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { RootStackParamList } from '../navigation/types';
import { syncService } from '../services/syncService';

type Props = NativeStackScreenProps<RootStackParamList, 'Onboarding'>;

const HIGHLIGHTS = [
  {
    icon: 'folder-lock-outline',
    title: 'Scoped Storage & User Control',
    description:
      'SyncFlow only accesses folders you explicitly select through Android’s native folder picker.',
  },
  {
    icon: 'google-drive',
    title: 'Direct Google Drive Sync',
    description:
      'Connect your Google account via secure OAuth 2.0 and back up straight to your Drive folders.',
  },
  {
    icon: 'cloud-sync-outline',
    title: 'Reliable Background & Offline Queue',
    description:
      'Pending files stay queued in local storage and resume automatically via WorkManager when online.',
  },
  {
    icon: 'shield-check-outline',
    title: 'Privacy & Safe Defaults',
    description:
      'Remote Drive files are never deleted when local files are removed unless you explicitly enable it.',
  },
];

export function OnboardingScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const { updateSettings } = useSyncFlow();
  const [submitting, setSubmitting] = useState(false);

  const finishOnboarding = async (goToConnect: boolean) => {
    setSubmitting(true);
    try {
      await syncService.ensureNotificationPermission().catch(() => false);
      await updateSettings({ onboardingCompleted: true });
      if (goToConnect) {
        navigation.replace('MainTabs');
        setTimeout(() => {
          navigation.navigate('GoogleDriveConnection');
        }, 50);
      } else {
        navigation.replace('MainTabs');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <SafeAreaView
      style={[styles.safe, { backgroundColor: palette.background }]}
    >
      <ScrollView
        contentContainerStyle={styles.scroll}
        showsVerticalScrollIndicator={false}
      >
        <View style={styles.hero}>
          <View style={styles.logoBox}>
            <Image
              source={require('../../assets/bootsplash_logo.png')}
              style={styles.logo}
              resizeMode="contain"
            />
          </View>
          <Text style={[styles.heading, { color: palette.textPrimary }]}>
            Welcome to SyncFlow
          </Text>
          <Text style={[styles.subheading, { color: palette.textSecondary }]}>
            Automatic, privacy-first Google Drive folder backup for Android.
          </Text>
        </View>

        <View style={styles.cards}>
          {HIGHLIGHTS.map((item) => (
            <View
              key={item.title}
              style={[
                styles.card,
                {
                  backgroundColor: palette.surface,
                  borderColor: palette.border,
                },
              ]}
            >
              <View
                style={[
                  styles.iconBadge,
                  { backgroundColor: palette.primaryContainer },
                ]}
              >
                <Icon name={item.icon} size={22} color={palette.primary} />
              </View>
              <View style={styles.cardCopy}>
                <Text style={[styles.cardTitle, { color: palette.textPrimary }]}>
                  {item.title}
                </Text>
                <Text
                  style={[styles.cardDesc, { color: palette.textSecondary }]}
                >
                  {item.description}
                </Text>
              </View>
            </View>
          ))}
        </View>

        <View
          style={[
            styles.disclosure,
            {
              backgroundColor: palette.surfaceVariant,
              borderColor: palette.border,
            },
          ]}
        >
          <Icon name="information-outline" size={18} color={palette.primary} />
          <Text style={[styles.disclosureText, { color: palette.textSecondary }]}>
            When automatic sync is enabled, SyncFlow schedules Android WorkManager
            background tasks to upload files from your chosen folders to Google
            Drive and shows upload status notifications.
          </Text>
        </View>
      </ScrollView>

      <View
        style={[
          styles.footer,
          { backgroundColor: palette.background, borderTopColor: palette.border },
        ]}
      >
        <Button
          mode="contained"
          loading={submitting}
          disabled={submitting}
          onPress={() => finishOnboarding(true)}
          style={styles.primaryBtn}
          contentStyle={styles.btnContent}
        >
          Connect Google Drive
        </Button>
        <Button
          mode="text"
          disabled={submitting}
          onPress={() => finishOnboarding(false)}
        >
          Skip to Dashboard
        </Button>
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
  },
  scroll: {
    padding: 20,
    gap: 18,
  },
  hero: {
    alignItems: 'center',
    paddingVertical: 10,
    gap: 8,
  },
  logoBox: {
    width: 80,
    height: 80,
    borderRadius: 24,
    backgroundColor: '#0B1026',
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 4,
  },
  logo: {
    width: 52,
    height: 52,
  },
  heading: {
    fontSize: 25,
    fontWeight: '800',
    textAlign: 'center',
  },
  subheading: {
    fontSize: 14,
    textAlign: 'center',
    lineHeight: 20,
    paddingHorizontal: 12,
  },
  cards: {
    gap: 12,
  },
  card: {
    flexDirection: 'row',
    padding: 14,
    borderRadius: 18,
    borderWidth: 1,
    gap: 12,
    alignItems: 'flex-start',
  },
  iconBadge: {
    width: 42,
    height: 42,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  cardCopy: {
    flex: 1,
    gap: 3,
  },
  cardTitle: {
    fontSize: 15,
    fontWeight: '700',
  },
  cardDesc: {
    fontSize: 13,
    lineHeight: 19,
  },
  disclosure: {
    flexDirection: 'row',
    padding: 12,
    borderRadius: 14,
    borderWidth: 1,
    gap: 10,
    alignItems: 'flex-start',
  },
  disclosureText: {
    flex: 1,
    fontSize: 12,
    lineHeight: 17,
  },
  footer: {
    padding: 16,
    borderTopWidth: 1,
    gap: 8,
  },
  primaryBtn: {
    borderRadius: 14,
  },
  btnContent: {
    height: 48,
  },
});
