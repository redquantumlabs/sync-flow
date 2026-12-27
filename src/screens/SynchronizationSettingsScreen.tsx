import React, { useEffect, useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import {
  Button,
  SegmentedButtons,
  Switch,
  TextInput,
} from 'react-native-paper';
import type { CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { MainTabParamList, RootStackParamList } from '../navigation/types';
import { syncService } from '../services/syncService';
import type { ThemeMode } from '../types/syncflow';
import { parseExtensionsInput } from '../utils/formatters';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'SynchronizationSettings'>,
  NativeStackScreenProps<RootStackParamList>
>;

export function SynchronizationSettingsScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const { settings, updateSettings } = useSyncFlow();

  const [extText, setExtText] = useState(settings.excludedExtensions.join(', '));
  const [maxSizeText, setMaxSizeText] = useState(String(settings.maxFileSizeMb));
  const [maxRetriesText, setMaxRetriesText] = useState(String(settings.maxRetries));
  const [confirmRemoteDelete, setConfirmRemoteDelete] = useState(false);
  const [savingLimits, setSavingLimits] = useState(false);
  const [notifFeedback, setNotifFeedback] = useState<string | null>(null);

  useEffect(() => {
    setExtText(settings.excludedExtensions.join(', '));
    setMaxSizeText(String(settings.maxFileSizeMb));
    setMaxRetriesText(String(settings.maxRetries));
  }, [
    settings.excludedExtensions,
    settings.maxFileSizeMb,
    settings.maxRetries,
  ]);

  const handleToggleWifiOnly = (value: boolean) => {
    updateSettings({
      wifiOnly: value,
      mobileDataAllowed: value ? false : settings.mobileDataAllowed,
    }).catch(() => {});
  };

  const handleToggleMobileData = (value: boolean) => {
    updateSettings({
      mobileDataAllowed: value,
      wifiOnly: value ? false : settings.wifiOnly,
    }).catch(() => {});
  };

  const handleToggleNotifications = async (value: boolean) => {
    setNotifFeedback(null);
    if (value) {
      const granted = await syncService
        .ensureNotificationPermission()
        .catch(() => false);
      if (!granted) {
        setNotifFeedback(
          'Notification permission is denied in Android system settings.',
        );
      }
    }
    await updateSettings({ notificationsEnabled: value }).catch(() => {});
  };

  const handleTestNotification = async () => {
    setNotifFeedback(null);
    const granted = await syncService
      .ensureNotificationPermission()
      .catch(() => false);
    if (!granted) {
      setNotifFeedback(
        'Allow notifications in Android App Settings to see SyncFlow alerts.',
      );
      return;
    }
    await syncService.sendTestNotification().catch(() => {});
    setNotifFeedback('Test notification sent to your status bar.');
  };

  const handleSaveRules = async () => {
    const parsedSize = Math.max(1, parseInt(maxSizeText, 10) || 512);
    const parsedRetries = Math.max(0, Math.min(20, parseInt(maxRetriesText, 10) || 5));
    setSavingLimits(true);
    try {
      await updateSettings({
        excludedExtensions: parseExtensionsInput(extText),
        maxFileSizeMb: parsedSize,
        maxRetries: parsedRetries,
      });
    } finally {
      setSavingLimits(false);
    }
  };

  return (
    <ScrollView
      style={[styles.screen, { backgroundColor: palette.background }]}
      contentContainerStyle={styles.content}
    >
      {/* Sync & Network */}
      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
          Synchronization & Network
        </Text>

        <SettingRow
          title="Automatic Synchronization"
          subtitle="Monitor selected folders and queue changes automatically"
          value={settings.autoSyncEnabled}
          onValueChange={(v) =>
            updateSettings({ autoSyncEnabled: v }).catch(() => {})
          }
        />

        <SettingRow
          title="Wi-Fi Only Uploads"
          subtitle="Restrict background uploads to unmetered Wi-Fi connections"
          value={settings.wifiOnly}
          onValueChange={handleToggleWifiOnly}
        />

        <SettingRow
          title="Allow Mobile Data Uploads"
          subtitle="Upload over cellular data when Wi-Fi is unavailable"
          value={settings.mobileDataAllowed}
          onValueChange={handleToggleMobileData}
        />

        <SettingRow
          title="Battery-Friendly Sync"
          subtitle="Defer background uploads when battery is low"
          value={settings.batteryFriendly}
          onValueChange={(v) =>
            updateSettings({ batteryFriendly: v }).catch(() => {})
          }
        />

        <SettingRow
          title="Notifications"
          subtitle="Show ongoing upload progress and failure alerts"
          value={settings.notificationsEnabled}
          onValueChange={handleToggleNotifications}
        />

        {settings.notificationsEnabled ? (
          <View style={styles.notifActionRow}>
            <Button
              mode="outlined"
              compact
              icon="bell-ring-outline"
              onPress={handleTestNotification}
            >
              Send Test Notification
            </Button>
            {notifFeedback ? (
              <Text style={[styles.notifHint, { color: palette.textSecondary }]}>
                {notifFeedback}
              </Text>
            ) : null}
          </View>
        ) : null}

        <View style={styles.fieldBlock}>
          <Text style={[styles.fieldLabel, { color: palette.textSecondary }]}>
            Background Scan Interval (WorkManager)
          </Text>
          <SegmentedButtons
            value={String(settings.backgroundSyncIntervalMinutes)}
            onValueChange={(val) =>
              updateSettings({
                backgroundSyncIntervalMinutes: Number(val),
              }).catch(() => {})
            }
            buttons={[
              { value: '15', label: '15m' },
              { value: '30', label: '30m' },
              { value: '60', label: '1h' },
              { value: '180', label: '3h' },
            ]}
          />
        </View>
      </View>

      {/* File Rules & Retry Behavior */}
      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
          File Filters & Retry Policy
        </Text>

        <SettingRow
          title="Include Hidden Files"
          subtitle="Sync files and folders starting with a dot (.)"
          value={settings.includeHiddenFiles}
          onValueChange={(v) =>
            updateSettings({ includeHiddenFiles: v }).catch(() => {})
          }
        />

        <TextInput
          label="Excluded Extensions (comma-separated)"
          mode="outlined"
          value={extText}
          onChangeText={setExtText}
          placeholder="tmp, part, crdownload, lock"
        />

        <View style={styles.splitInputs}>
          <TextInput
            label="Max File Size (MB)"
            mode="outlined"
            keyboardType="numeric"
            value={maxSizeText}
            onChangeText={setMaxSizeText}
            style={styles.halfInput}
          />
          <TextInput
            label="Max Auto Retries"
            mode="outlined"
            keyboardType="numeric"
            value={maxRetriesText}
            onChangeText={setMaxRetriesText}
            style={styles.halfInput}
          />
        </View>

        <Button
          mode="contained-tonal"
          loading={savingLimits}
          disabled={savingLimits}
          onPress={handleSaveRules}
          style={styles.saveBtn}
        >
          Save Filter & Retry Rules
        </Button>
      </View>

      {/* Delete Behavior */}
      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
          Deletion Behavior
        </Text>
        <SettingRow
          title="Delete from Drive When Deleted Locally"
          subtitle="Global setting (off by default). When enabled, applies to all folders. When off, you can enable it per folder in Folders."
          value={settings.deleteRemoteOnLocalDelete}
          onValueChange={(v) => {
            if (v) {
              setConfirmRemoteDelete(true);
            } else {
              updateSettings({ deleteRemoteOnLocalDelete: false }).catch(
                () => {},
              );
            }
          }}
        />
      </View>

      {/* Appearance & Account */}
      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
          Appearance & Account
        </Text>
        <SegmentedButtons
          value={settings.themeMode}
          onValueChange={(value) =>
            updateSettings({ themeMode: value as ThemeMode }).catch(() => {})
          }
          buttons={[
            { value: 'system', label: 'System' },
            { value: 'light', label: 'Light' },
            { value: 'dark', label: 'Dark' },
          ]}
        />
        <Button
          mode="outlined"
          icon="account-cog-outline"
          onPress={() => navigation.navigate('AccountSettings')}
          style={styles.accountBtn}
        >
          Open Account Settings
        </Button>
      </View>

      <ConfirmDialog
        visible={confirmRemoteDelete}
        title="Enable Remote Drive Deletion?"
        message="When enabled, files deleted from a monitored local folder will also be trashed in Google Drive during synchronization. Keep this off if you want cloud backups preserved."
        confirmLabel="Enable Remote Delete"
        destructive
        onConfirm={() => {
          setConfirmRemoteDelete(false);
          updateSettings({ deleteRemoteOnLocalDelete: true }).catch(() => {});
        }}
        onCancel={() => setConfirmRemoteDelete(false)}
      />
    </ScrollView>
  );
}

function SettingRow({
  title,
  subtitle,
  value,
  onValueChange,
}: {
  title: string;
  subtitle: string;
  value: boolean;
  onValueChange: (next: boolean) => void;
}) {
  const { palette } = useAppTheme();

  return (
    <View style={styles.settingRow}>
      <View style={styles.settingCopy}>
        <Text style={[styles.settingTitle, { color: palette.textPrimary }]}>
          {title}
        </Text>
        <Text style={[styles.settingSub, { color: palette.textSecondary }]}>
          {subtitle}
        </Text>
      </View>
      <Switch value={value} onValueChange={onValueChange} />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
  },
  content: {
    padding: 16,
    gap: 14,
    paddingBottom: 28,
  },
  card: {
    borderRadius: 20,
    borderWidth: 1,
    padding: 16,
    gap: 14,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '700',
  },
  settingRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
  },
  settingCopy: {
    flex: 1,
    gap: 2,
  },
  settingTitle: {
    fontSize: 14,
    fontWeight: '600',
  },
  settingSub: {
    fontSize: 12,
    lineHeight: 17,
  },
  fieldBlock: {
    gap: 8,
  },
  fieldLabel: {
    fontSize: 12,
    fontWeight: '600',
  },
  splitInputs: {
    flexDirection: 'row',
    gap: 10,
  },
  halfInput: {
    flex: 1,
  },
  saveBtn: {
    borderRadius: 12,
  },
  notifActionRow: {
    alignItems: 'flex-start',
    gap: 6,
  },
  notifHint: {
    fontSize: 12,
  },
  accountBtn: {
    borderRadius: 12,
  },
});
