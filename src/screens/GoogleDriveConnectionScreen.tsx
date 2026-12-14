import React, { useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { Button } from 'react-native-paper';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StatusBadge } from '../components/StatusBadge';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { RootStackParamList } from '../navigation/types';
import { formatBytes, formatTimestamp } from '../utils/formatters';

type Props = NativeStackScreenProps<
  RootStackParamList,
  'GoogleDriveConnection'
>;

export function GoogleDriveConnectionScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const insets = useSafeAreaInsets();
  const { account, isBusy, connectAccount, disconnectAccount } = useSyncFlow();
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [confirmDisconnect, setConfirmDisconnect] = useState(false);

  const isConnected = account?.status === 'connected';

  const handleConnect = async () => {
    setErrorMessage(null);
    try {
      await connectAccount();
    } catch (err) {
      setErrorMessage(
        err instanceof Error
          ? err.message
          : 'Failed to connect Google Drive account.',
      );
    }
  };

  const handleDisconnect = async () => {
    setConfirmDisconnect(false);
    setErrorMessage(null);
    try {
      await disconnectAccount();
    } catch (err) {
      setErrorMessage(
        err instanceof Error
          ? err.message
          : 'Failed to disconnect Google account.',
      );
    }
  };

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
        <View style={styles.headerRow}>
          <View
            style={[
              styles.driveBadge,
              { backgroundColor: palette.primaryContainer },
            ]}
          >
            <Icon name="google-drive" size={30} color={palette.primary} />
          </View>
          <View style={styles.headerText}>
            <Text style={[styles.title, { color: palette.textPrimary }]}>
              Google Drive Account
            </Text>
            <StatusBadge
              label={
                isConnected
                  ? 'Connected'
                  : account?.status === 'expired'
                  ? 'Session Expired'
                  : 'Not Connected'
              }
              icon={
                isConnected
                  ? 'check-circle-outline'
                  : account?.status === 'expired'
                  ? 'account-alert-outline'
                  : 'link-off'
              }
              color={
                isConnected
                  ? palette.success
                  : account?.status === 'expired'
                  ? palette.warning
                  : palette.textMuted
              }
              backgroundColor={
                isConnected
                  ? palette.successContainer
                  : account?.status === 'expired'
                  ? palette.warningContainer
                  : palette.surfaceVariant
              }
            />
          </View>
        </View>

        {account?.email ? (
          <View
            style={[
              styles.accountBox,
              {
                backgroundColor: palette.surfaceVariant,
                borderColor: palette.border,
              },
            ]}
          >
            <Text style={[styles.accountName, { color: palette.textPrimary }]}>
              {account.displayName || account.email}
            </Text>
            <Text style={[styles.accountEmail, { color: palette.textSecondary }]}>
              {account.email}
            </Text>
            {account.connectedAt ? (
              <Text style={[styles.accountMeta, { color: palette.textMuted }]}>
                Connected {formatTimestamp(account.connectedAt)}
              </Text>
            ) : null}
            {account.storageLimitBytes ? (
              <Text style={[styles.accountMeta, { color: palette.textMuted }]}>
                Drive Storage: {formatBytes(account.storageUsedBytes)} of{' '}
                {formatBytes(account.storageLimitBytes)} used
              </Text>
            ) : null}
          </View>
        ) : (
          <Text style={[styles.emptyCopy, { color: palette.textSecondary }]}>
            Sign in with Google using OAuth 2.0 to browse your Drive folders and
            enable automatic folder backups. SyncFlow never sees or stores your
            Google password.
          </Text>
        )}

        {errorMessage || account?.lastError ? (
          <View
            style={[
              styles.errorBox,
              { backgroundColor: palette.errorContainer },
            ]}
          >
            <Icon name="alert-circle-outline" size={18} color={palette.error} />
            <Text style={[styles.errorText, { color: palette.error }]}>
              {errorMessage ?? account?.lastError}
            </Text>
          </View>
        ) : null}

        <View style={styles.actions}>
          {!isConnected ? (
            <Button
              mode="contained"
              icon="google"
              loading={isBusy}
              disabled={isBusy}
              onPress={handleConnect}
              style={styles.button}
              contentStyle={styles.buttonContent}
            >
              {account?.status === 'expired'
                ? 'Reconnect Google Account'
                : 'Connect Google Account'}
            </Button>
          ) : (
            <>
              <Button
                mode="contained"
                icon="folder-plus-outline"
                onPress={() => navigation.navigate('LocalFolderSelection')}
                style={styles.button}
                contentStyle={styles.buttonContent}
              >
                Select Local Folders
              </Button>
              <Button
                mode="outlined"
                icon="account-switch-outline"
                loading={isBusy}
                disabled={isBusy}
                onPress={handleConnect}
                style={styles.button}
              >
                Switch / Re-authorize Account
              </Button>
              <Button
                mode="text"
                textColor={palette.error}
                disabled={isBusy}
                onPress={() => setConfirmDisconnect(true)}
              >
                Disconnect Account
              </Button>
            </>
          )}
        </View>
      </View>

      <View
        style={[
          styles.card,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.scopeTitle, { color: palette.textPrimary }]}>
          Requested Permissions
        </Text>
        <View style={styles.scopeItem}>
          <Icon name="check" size={16} color={palette.success} />
          <Text style={[styles.scopeText, { color: palette.textSecondary }]}>
            Google Drive access (`drive`) — needed to browse existing destination
            folders, create backup folders, and upload/update your backed-up
            files.
          </Text>
        </View>
        <View style={styles.scopeItem}>
          <Icon name="check" size={16} color={palette.success} />
          <Text style={[styles.scopeText, { color: palette.textSecondary }]}>
            Account email & profile — displays which Google account is receiving
            your backups.
          </Text>
        </View>
      </View>

      <ConfirmDialog
        visible={confirmDisconnect}
        title="Disconnect Google Account?"
        message="Pending uploads will pause until you reconnect a Google Drive account. Your local folder selections and upload history are kept."
        confirmLabel="Disconnect"
        destructive
        onConfirm={handleDisconnect}
        onCancel={() => setConfirmDisconnect(false)}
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
    gap: 16,
  },
  card: {
    borderRadius: 20,
    borderWidth: 1,
    padding: 18,
    gap: 14,
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  driveBadge: {
    width: 56,
    height: 56,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
  },
  headerText: {
    flex: 1,
    gap: 6,
  },
  title: {
    fontSize: 18,
    fontWeight: '700',
  },
  accountBox: {
    borderRadius: 14,
    borderWidth: 1,
    padding: 14,
    gap: 4,
  },
  accountName: {
    fontSize: 16,
    fontWeight: '700',
  },
  accountEmail: {
    fontSize: 14,
  },
  accountMeta: {
    fontSize: 12,
    marginTop: 2,
  },
  emptyCopy: {
    fontSize: 14,
    lineHeight: 20,
  },
  errorBox: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 8,
    borderRadius: 12,
    padding: 12,
  },
  errorText: {
    flex: 1,
    fontSize: 13,
    lineHeight: 18,
  },
  actions: {
    gap: 10,
  },
  button: {
    borderRadius: 12,
  },
  buttonContent: {
    height: 46,
  },
  scopeTitle: {
    fontSize: 15,
    fontWeight: '700',
  },
  scopeItem: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 8,
  },
  scopeText: {
    flex: 1,
    fontSize: 13,
    lineHeight: 19,
  },
});
