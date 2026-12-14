import React, { useMemo, useState } from 'react';
import { FlatList, ScrollView, StyleSheet, Text, View } from 'react-native';
import { Button, Chip } from 'react-native-paper';
import type { CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { EmptyState } from '../components/EmptyState';
import { UploadItemCard } from '../components/UploadItemCard';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { MainTabParamList, RootStackParamList } from '../navigation/types';
import type { UploadStatus } from '../types/syncflow';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'UploadActivity'>,
  NativeStackScreenProps<RootStackParamList>
>;

type FilterOption = 'ALL' | UploadStatus;

const FILTERS: { key: FilterOption; label: string }[] = [
  { key: 'ALL', label: 'All' },
  { key: 'UPLOADING', label: 'Uploading' },
  { key: 'PENDING', label: 'Pending' },
  { key: 'WAITING_FOR_INTERNET', label: 'Waiting Internet' },
  { key: 'FILE_MODIFIED', label: 'Modified' },
  { key: 'UPLOADED', label: 'Uploaded' },
  { key: 'FAILED', label: 'Failed' },
];

function ItemSeparator() {
  return <View style={styles.separator} />;
}

export function UploadActivityScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const {
    uploads,
    failedUploads,
    retryUpload,
    removeUploadItem,
    clearCompletedHistory,
    refreshAll,
  } = useSyncFlow();

  const [filter, setFilter] = useState<FilterOption>('ALL');
  const [refreshing, setRefreshing] = useState(false);
  const [confirmClear, setConfirmClear] = useState(false);

  const uploadedCount = useMemo(
    () => uploads.filter((u) => u.status === 'UPLOADED').length,
    [uploads],
  );

  const filtered = useMemo(() => {
    if (filter === 'ALL') {
      return uploads;
    }
    return uploads.filter((u) => u.status === filter);
  }, [filter, uploads]);

  const handleRefresh = async () => {
    setRefreshing(true);
    try {
      await refreshAll();
    } finally {
      setRefreshing(false);
    }
  };

  return (
    <View style={[styles.screen, { backgroundColor: palette.background }]}>
      <View
        style={[
          styles.filterBar,
          { backgroundColor: palette.surface, borderBottomColor: palette.border },
        ]}
      >
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.chips}
        >
          {FILTERS.map((opt) => (
            <Chip
              key={opt.key}
              selected={filter === opt.key}
              onPress={() => setFilter(opt.key)}
              showSelectedOverlay
              style={styles.chip}
            >
              {opt.label}
            </Chip>
          ))}
        </ScrollView>

        <View style={styles.barActions}>
          {failedUploads.length > 0 ? (
            <Button
              compact
              mode="contained-tonal"
              icon="alert-circle-outline"
              onPress={() => navigation.navigate('FailedUploads')}
            >
              Failed ({failedUploads.length})
            </Button>
          ) : (
            <Text style={[styles.countText, { color: palette.textMuted }]}>
              {filtered.length} item{filtered.length === 1 ? '' : 's'}
            </Text>
          )}
          <Button
            compact
            mode="text"
            disabled={uploadedCount === 0}
            onPress={() => setConfirmClear(true)}
          >
            Clear Uploaded
          </Button>
        </View>
      </View>

      <FlatList
        data={filtered}
        keyExtractor={(item) => item.id}
        refreshing={refreshing}
        onRefresh={handleRefresh}
        contentContainerStyle={styles.listContent}
        ItemSeparatorComponent={ItemSeparator}
        ListEmptyComponent={
          <EmptyState
            icon="history"
            title="No matching activity"
            description={
              filter === 'ALL'
                ? 'Detected files and uploads will appear here with live progress and status.'
                : `No files currently in "${FILTERS.find((f) => f.key === filter)?.label}" status.`
            }
          />
        }
        renderItem={({ item }) => (
          <UploadItemCard
            item={item}
            onRetry={(id) => retryUpload(id).catch(() => {})}
            onRemove={(id) => removeUploadItem(id).catch(() => {})}
          />
        )}
      />

      <ConfirmDialog
        visible={confirmClear}
        title="Clear Uploaded History?"
        message={`Remove ${uploadedCount} completed upload ${uploadedCount === 1 ? 'entry' : 'entries'} from Activity? Files already backed up in Google Drive will not be affected, and pending or failed items will remain.`}
        confirmLabel="Clear Uploaded"
        destructive
        onConfirm={() => {
          setConfirmClear(false);
          clearCompletedHistory().catch(() => {});
        }}
        onCancel={() => setConfirmClear(false)}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
  },
  filterBar: {
    borderBottomWidth: 1,
    paddingTop: 10,
    paddingBottom: 6,
    gap: 6,
  },
  chips: {
    paddingHorizontal: 14,
    gap: 8,
  },
  chip: {
    borderRadius: 999,
  },
  barActions: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 14,
  },
  countText: {
    fontSize: 12,
    fontWeight: '600',
  },
  listContent: {
    padding: 16,
    paddingBottom: 28,
  },
  separator: {
    height: 10,
  },
});
