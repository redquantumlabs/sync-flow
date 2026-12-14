import React, { useEffect, useState } from 'react';
import {
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { Button, ProgressBar } from 'react-native-paper';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import type { CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { EmptyState } from '../components/EmptyState';
import { SectionHeader } from '../components/SectionHeader';
import { StatCard } from '../components/StatCard';
import { StatusBadge } from '../components/StatusBadge';
import { UploadItemCard } from '../components/UploadItemCard';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { MainTabParamList, RootStackParamList } from '../navigation/types';
import { syncService } from '../services/syncService';
import {
  formatRelativeTimeWithClock,
  getSyncStateMeta,
} from '../utils/formatters';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'HomeDashboard'>,
  NativeStackScreenProps<RootStackParamList>
>;

export function HomeDashboardScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const {
    account,
    stats,
    mappings,
    uploads,
    settings,
    network,
    refreshAll,
    syncNow,
    retryUpload,
  } = useSyncFlow();

  const [refreshing, setRefreshing] = useState(false);
  const [syncingTrigger, setSyncingTrigger] = useState(false);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [, setTimeTick] = useState(0);

  useEffect(() => {
    if (!stats.lastSyncAt) {
      return;
    }
    const id = setInterval(() => {
      setTimeTick((n) => n + 1);
    }, 30_000);
    return () => clearInterval(id);
  }, [stats.lastSyncAt]);

  const syncStateMeta = getSyncStateMeta(stats.syncState, palette);
  const isConnected = account?.status === 'connected';
  const recentUploads = uploads.slice(0, 4);

  const handleRefresh = async () => {
    setRefreshing(true);
    try {
      await refreshAll();
    } finally {
      setRefreshing(false);
    }
  };

  const handleSyncNow = async () => {
    setSyncError(null);
    if (!isConnected) {
      navigation.navigate('GoogleDriveConnection');
      return;
    }
    if (mappings.length === 0) {
      navigation.navigate('FolderMapping');
      return;
    }
    setSyncingTrigger(true);
    try {
      if (settings.notificationsEnabled) {
        await syncService.ensureNotificationPermission().catch(() => false);
      }
      await syncNow();
    } catch (err) {
      setSyncError(
        err instanceof Error ? err.message : 'Unable to start synchronization.',
      );
    } finally {
      setSyncingTrigger(false);
    }
  };

  return (
    <ScrollView
      style={[styles.screen, { backgroundColor: palette.background }]}
      contentContainerStyle={styles.content}
      refreshControl={
        <RefreshControl refreshing={refreshing} onRefresh={handleRefresh} />
      }
    >
      {/* Hero Sync Status Card */}
      <View
        style={[
          styles.heroCard,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <View style={styles.heroTop}>
          <StatusBadge
            label={syncStateMeta.label}
            icon={syncStateMeta.icon}
            color={syncStateMeta.color}
            backgroundColor={syncStateMeta.bgColor}
          />
          <View style={styles.networkPill}>
            <Icon
              name={
                !network.isConnected
                  ? 'wifi-off'
                  : network.isWifi
                  ? 'wifi'
                  : 'signal-cellular-3'
              }
              size={14}
              color={
                network.isConnected ? palette.textSecondary : palette.offline
              }
            />
            <Text style={[styles.networkText, { color: palette.textSecondary }]}>
              {network.typeLabel}
            </Text>
          </View>
        </View>

        <Text style={[styles.heroTitle, { color: palette.textPrimary }]}>
          {isConnected
            ? stats.currentFileName
              ? `Uploading ${stats.currentFileName}`
              : 'Automatic Backup Ready'
            : 'Connect Google Drive'}
        </Text>
        <Text style={[styles.heroSub, { color: palette.textSecondary }]}>
          {isConnected
            ? `Last successful sync: ${formatRelativeTimeWithClock(stats.lastSyncAt)}`
            : 'Link your Google account to start backing up local folders.'}
        </Text>

        {stats.syncState === 'SYNCING' ? (
          <View style={styles.progressBlock}>
            <ProgressBar
              progress={Math.max(0, Math.min(1, stats.currentProgress / 100))}
              color={palette.primary}
              style={styles.progressBar}
            />
            <Text style={[styles.progressLabel, { color: palette.textMuted }]}>
              {Math.round(stats.currentProgress)}% completed
            </Text>
          </View>
        ) : null}

        {syncError || stats.lastError ? (
          <View
            style={[
              styles.errorBanner,
              { backgroundColor: palette.errorContainer },
            ]}
          >
            <Icon name="alert-circle-outline" size={16} color={palette.error} />
            <Text style={[styles.errorBannerText, { color: palette.error }]}>
              {syncError ?? stats.lastError}
            </Text>
          </View>
        ) : null}

        <Button
          mode="contained"
          icon={isConnected ? 'sync' : 'google'}
          loading={syncingTrigger || stats.syncState === 'SCANNING'}
          disabled={syncingTrigger}
          onPress={handleSyncNow}
          style={styles.syncButton}
          contentStyle={styles.syncButtonContent}
        >
          {isConnected
            ? mappings.length === 0
              ? 'Configure Backup Folders'
              : 'Sync Now'
            : 'Connect Google Drive'}
        </Button>
      </View>

      {/* Google Drive Account Strip */}
      <Pressable
        onPress={() => navigation.navigate('GoogleDriveConnection')}
        style={({ pressed }) => [
          styles.accountRow,
          {
            backgroundColor: palette.surface,
            borderColor: palette.border,
            opacity: pressed ? 0.86 : 1,
          },
        ]}
      >
        <View
          style={[
            styles.accountIcon,
            { backgroundColor: palette.primaryContainer },
          ]}
        >
          <Icon name="google-drive" size={20} color={palette.primary} />
        </View>
        <View style={styles.accountCopy}>
          <Text style={[styles.accountLabel, { color: palette.textPrimary }]}>
            {account?.email ? account.email : 'No Google account linked'}
          </Text>
          <Text style={[styles.accountHint, { color: palette.textMuted }]}>
            {isConnected
              ? 'Tap to manage connection & storage'
              : 'Tap to sign in with OAuth 2.0'}
          </Text>
        </View>
        <Icon name="chevron-right" size={22} color={palette.textMuted} />
      </Pressable>

      {/* Metrics Grid */}
      <View style={styles.grid}>
        <StatCard
          title="Monitored Folders"
          value={stats.monitoredFoldersCount}
          icon="folder-sync-outline"
          accentColor={palette.primary}
          onPress={() => navigation.navigate('FolderMapping')}
        />
        <StatCard
          title="Files Uploaded"
          value={stats.totalUploadedCount}
          icon="cloud-check-outline"
          accentColor={palette.success}
          onPress={() => navigation.navigate('UploadActivity')}
        />
        <StatCard
          title="Pending / Queued"
          value={stats.pendingCount + stats.waitingInternetCount}
          icon="clock-outline"
          accentColor={palette.warning}
          subtitle={
            stats.uploadingCount > 0
              ? `${stats.uploadingCount} uploading now`
              : undefined
          }
          onPress={() => navigation.navigate('UploadActivity')}
        />
        <StatCard
          title="Failed Uploads"
          value={stats.failedCount}
          icon="alert-circle-outline"
          accentColor={stats.failedCount > 0 ? palette.error : palette.textMuted}
          onPress={() => navigation.navigate('FailedUploads')}
        />
      </View>

      {/* Quick Actions */}
      <View style={styles.quickRow}>
        <Button
          mode="outlined"
          icon="folder-plus-outline"
          onPress={() => navigation.navigate('LocalFolderSelection')}
          style={styles.quickBtn}
        >
          Add Folder
        </Button>
        <Button
          mode="outlined"
          icon="account-cog-outline"
          onPress={() => navigation.navigate('AccountSettings')}
          style={styles.quickBtn}
        >
          Account
        </Button>
      </View>

      {/* Recent Activity */}
      <SectionHeader
        title="Recent Activity"
        actionLabel={uploads.length > 0 ? 'View All' : undefined}
        onAction={() => navigation.navigate('UploadActivity')}
      />

      {recentUploads.length === 0 ? (
        <EmptyState
          icon="cloud-upload-outline"
          title="No sync activity yet"
          description="Select local folders and map them to Google Drive destinations to start backing up files automatically."
          actionLabel="Set Up Folder Mapping"
          onAction={() => navigation.navigate('FolderMapping')}
        />
      ) : (
        <View style={styles.list}>
          {recentUploads.map((item) => (
            <UploadItemCard
              key={item.id}
              item={item}
              onRetry={(id) => retryUpload(id).catch(() => {})}
            />
          ))}
        </View>
      )}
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
    paddingBottom: 28,
  },
  heroCard: {
    borderRadius: 22,
    borderWidth: 1,
    padding: 18,
    gap: 10,
  },
  heroTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  networkPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
  networkText: {
    fontSize: 12,
    fontWeight: '600',
  },
  heroTitle: {
    fontSize: 20,
    fontWeight: '800',
    marginTop: 2,
  },
  heroSub: {
    fontSize: 13,
    lineHeight: 18,
  },
  progressBlock: {
    gap: 4,
    marginTop: 2,
  },
  progressBar: {
    height: 7,
    borderRadius: 4,
  },
  progressLabel: {
    fontSize: 12,
  },
  errorBanner: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    borderRadius: 12,
    padding: 10,
  },
  errorBannerText: {
    flex: 1,
    fontSize: 12,
    lineHeight: 17,
  },
  syncButton: {
    marginTop: 4,
    borderRadius: 14,
  },
  syncButtonContent: {
    height: 48,
  },
  accountRow: {
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 18,
    borderWidth: 1,
    padding: 14,
    gap: 12,
  },
  accountIcon: {
    width: 40,
    height: 40,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  accountCopy: {
    flex: 1,
    gap: 2,
  },
  accountLabel: {
    fontSize: 14,
    fontWeight: '700',
  },
  accountHint: {
    fontSize: 12,
  },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 12,
  },
  quickRow: {
    flexDirection: 'row',
    gap: 12,
  },
  quickBtn: {
    flex: 1,
    borderRadius: 12,
  },
  list: {
    gap: 10,
  },
});
