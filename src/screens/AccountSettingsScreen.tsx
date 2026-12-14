import React, { useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { Button, ProgressBar } from 'react-native-paper';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StatusBadge } from '../components/StatusBadge';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { RootStackParamList } from '../navigation/types';
import { formatBytes, formatTimestamp } from '../utils/formatters';

type Props = NativeStackScreenProps<RootStackParamList, 'AccountSettings'>;

export function AccountSettingsScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const insets = useSafeAreaInsets();
  const {
    account,
    buildInfo,
    isBusy,
    disconnectAccount,
    clearCompletedHistory,
  } = useSyncFlow();

  const [confirmDisconnect, setConfirmDisconnect] = useState(false);
  const [confirmClearHistory, setConfirmClearHistory] = useState(false);

  const isConnected = account?.status === 'connected';
  const used = account?.storageUsedBytes ?? 0;
  const limit = account?.storageLimitBytes ?? 0;
  const quotaRatio = limit > 0 ? Math.min(1, used / limit) : 0;

  return (
    <ScrollView
      style={[styles.screen, { backgroundColor: palette.background }]}
      contentContainerStyle={[
        styles.content,
        { paddingBottom: Math.max(24, insets.bottom + 16) },
      ]}
    >
      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <View style={styles.row}>
          <View
            style={[
              styles.avatar,
              { backgroundColor: palette.primaryContainer },
            ]}
          >
            <Icon name="account-circle-outline" size={28} color={palette.primary} />
          </View>
          <View style={styles.copy}>
            <Text style={[styles.name, { color: palette.textPrimary }]}>
              {account?.displayName || account?.email || 'Not Connected'}
            </Text>
            <Text style={[styles.email, { color: palette.textSecondary }]}>
              {account?.email || 'Link your Google Drive account'}
            </Text>
          </View>
          <StatusBadge
            label={isConnected ? 'Active' : 'Offline'}
            icon={isConnected ? 'check-circle-outline' : 'link-off'}
            color={isConnected ? palette.success : palette.textMuted}
            backgroundColor={
              isConnected ? palette.successContainer : palette.surfaceVariant
            }
          />
        </View>

        {limit > 0 ? (
          <View style={styles.quotaBox}>
            <Text style={[styles.quotaTitle, { color: palette.textSecondary }]}>
              Google Drive Storage: {formatBytes(used)} / {formatBytes(limit)}
            </Text>
            <ProgressBar
              progress={quotaRatio}
              color={quotaRatio > 0.9 ? palette.error : palette.primary}
              style={styles.quotaBar}
            />
          </View>
        ) : null}

        {account?.connectedAt ? (
          <Text style={[styles.meta, { color: palette.textMuted }]}>
            Authorized on {formatTimestamp(account.connectedAt)}
          </Text>
        ) : null}

        <View style={styles.actions}>
          <Button
            mode="contained-tonal"
            icon="google-drive"
            onPress={() => navigation.navigate('GoogleDriveConnection')}
            style={styles.btn}
          >
            {isConnected ? 'Manage Drive Connection' : 'Connect Google Drive'}
          </Button>
          {isConnected ? (
            <Button
              mode="outlined"
              textColor={palette.error}
              disabled={isBusy}
              onPress={() => setConfirmDisconnect(true)}
              style={styles.btn}
            >
              Disconnect Account
            </Button>
          ) : null}
        </View>
      </View>

      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
          Data & Privacy
        </Text>
        <Text style={[styles.body, { color: palette.textSecondary }]}>
          OAuth tokens are stored locally using Android Keystore-backed
          EncryptedSharedPreferences. SyncFlow only reads folders you explicitly
          authorize via Android’s Storage Access Framework and uploads them
          directly to your Google Drive.
        </Text>
        <Button
          mode="outlined"
          icon="broom"
          onPress={() => setConfirmClearHistory(true)}
          style={styles.btn}
        >
          Clear Completed Upload History
        </Button>
      </View>

      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.sectionTitle, { color: palette.textPrimary }]}>
          Application Info
        </Text>
        <Text style={[styles.meta, { color: palette.textSecondary }]}>
          App: {buildInfo.appName} ({buildInfo.isDebug ? 'Dev Build' : 'Production'})
        </Text>
        <Text style={[styles.meta, { color: palette.textSecondary }]}>
          Package: {buildInfo.packageName}
        </Text>
        <Text style={[styles.meta, { color: palette.textSecondary }]}>
          Version: {buildInfo.versionName} (Build {buildInfo.versionCode})
        </Text>
      </View>

      <ConfirmDialog
        visible={confirmDisconnect}
        title="Disconnect Google Account?"
        message="You will be signed out of Google Drive on this device and queued uploads will pause until you reconnect."
        confirmLabel="Disconnect"
        destructive
        onConfirm={() => {
          setConfirmDisconnect(false);
          disconnectAccount().catch(() => {});
        }}
        onCancel={() => setConfirmDisconnect(false)}
      />

      <ConfirmDialog
        visible={confirmClearHistory}
        title="Clear Upload History?"
        message="Remove completed upload entries from the local Activity list? Pending, failed, and active jobs will remain."
        confirmLabel="Clear"
        onConfirm={() => {
          setConfirmClearHistory(false);
          clearCompletedHistory().catch(() => {});
        }}
        onCancel={() => setConfirmClearHistory(false)}
      />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
  },
  content: {
    padding: 16,
    gap: 14,
  },
  card: {
    borderRadius: 20,
    borderWidth: 1,
    padding: 16,
    gap: 12,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  avatar: {
    width: 48,
    height: 48,
    borderRadius: 24,
    alignItems: 'center',
    justifyContent: 'center',
  },
  copy: {
    flex: 1,
    gap: 2,
  },
  name: {
    fontSize: 16,
    fontWeight: '700',
  },
  email: {
    fontSize: 13,
  },
  quotaBox: {
    gap: 6,
  },
  quotaTitle: {
    fontSize: 12,
    fontWeight: '600',
  },
  quotaBar: {
    height: 7,
    borderRadius: 4,
  },
  meta: {
    fontSize: 12,
  },
  actions: {
    gap: 8,
  },
  btn: {
    borderRadius: 12,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '700',
  },
  body: {
    fontSize: 13,
    lineHeight: 19,
  },
});
