import React, { useState } from 'react';
import { FlatList, StyleSheet, Text, View } from 'react-native';
import { Button } from 'react-native-paper';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { EmptyState } from '../components/EmptyState';
import { UploadItemCard } from '../components/UploadItemCard';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { RootStackParamList } from '../navigation/types';

type Props = NativeStackScreenProps<RootStackParamList, 'FailedUploads'>;

function ItemSeparator() {
  return <View style={styles.separator} />;
}

export function FailedUploadsScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const insets = useSafeAreaInsets();
  const { failedUploads, retryUpload, retryAllFailed, removeUploadItem } =
    useSyncFlow();
  const [retryingAll, setRetryingAll] = useState(false);

  const handleRetryAll = async () => {
    setRetryingAll(true);
    try {
      await retryAllFailed();
    } finally {
      setRetryingAll(false);
    }
  };

  return (
    <View style={[styles.screen, { backgroundColor: palette.background }]}>
      {failedUploads.length > 0 ? (
        <View
          style={[
            styles.headerBar,
            { backgroundColor: palette.surface, borderBottomColor: palette.border },
          ]}
        >
          <Text style={[styles.headerCount, { color: palette.textPrimary }]}>
            {failedUploads.length} failed upload
            {failedUploads.length === 1 ? '' : 's'}
          </Text>
          <Button
            mode="contained"
            icon="refresh"
            compact
            loading={retryingAll}
            disabled={retryingAll}
            onPress={handleRetryAll}
          >
            Retry All
          </Button>
        </View>
      ) : null}

      <FlatList
        data={failedUploads}
        keyExtractor={(item) => item.id}
        contentContainerStyle={[
          styles.listContent,
          { paddingBottom: Math.max(28, insets.bottom + 16) },
        ]}
        ItemSeparatorComponent={ItemSeparator}
        ListEmptyComponent={
          <EmptyState
            icon="check-circle-outline"
            title="No failed uploads"
            description="Every queued file has either uploaded cleanly or is waiting to retry automatically."
            actionLabel="Back to Activity"
            onAction={() => navigation.goBack()}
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
    </View>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
  },
  headerBar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 16,
    paddingVertical: 12,
    borderBottomWidth: 1,
  },
  headerCount: {
    fontSize: 15,
    fontWeight: '700',
  },
  listContent: {
    padding: 16,
    paddingBottom: 28,
  },
  separator: {
    height: 10,
  },
});
