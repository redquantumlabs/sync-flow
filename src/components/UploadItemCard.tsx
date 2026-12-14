import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { Button, ProgressBar } from 'react-native-paper';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import { useAppTheme } from '../context/ThemeContext';
import type { UploadItem } from '../types/syncflow';
import {
  formatBytes,
  formatTimestamp,
  getUploadStatusMeta,
} from '../utils/formatters';
import { StatusBadge } from './StatusBadge';

interface UploadItemCardProps {
  item: UploadItem;
  onRetry?: (id: string) => void;
  onRemove?: (id: string) => void;
}

export function UploadItemCard({
  item,
  onRetry,
  onRemove,
}: UploadItemCardProps) {
  const { palette } = useAppTheme();
  const statusMeta = getUploadStatusMeta(item.status, palette);
  const showProgress =
    item.status === 'UPLOADING' ||
    (item.status === 'PENDING' && item.progress > 0);
  const canRetry =
    item.status === 'FAILED' || item.status === 'WAITING_FOR_INTERNET';

  return (
    <View
      style={[
        styles.card,
        { backgroundColor: palette.surface, borderColor: palette.border },
      ]}
    >
      <View style={styles.topRow}>
        <View
          style={[
            styles.fileIcon,
            { backgroundColor: palette.surfaceVariant },
          ]}
        >
          <Icon
            name="file-document-outline"
            size={20}
            color={palette.primary}
          />
        </View>
        <View style={styles.titleBlock}>
          <Text
            style={[styles.fileName, { color: palette.textPrimary }]}
            numberOfLines={1}
          >
            {item.fileName}
          </Text>
          <Text style={[styles.metaText, { color: palette.textMuted }]}>
            {formatBytes(item.fileSize)} •{' '}
            {formatTimestamp(item.uploadedAt ?? item.updatedAt)}
          </Text>
        </View>
        <StatusBadge
          label={statusMeta.label}
          icon={statusMeta.icon}
          color={statusMeta.color}
          backgroundColor={statusMeta.bgColor}
        />
      </View>

      <View style={styles.pathRow}>
        <Icon name="folder-outline" size={14} color={palette.textMuted} />
        <Text
          style={[styles.pathText, { color: palette.textSecondary }]}
          numberOfLines={1}
        >
          {item.sourceFolderName}
        </Text>
        <Icon name="arrow-right" size={14} color={palette.textMuted} />
        <Icon name="google-drive" size={14} color={palette.textMuted} />
        <Text
          style={[styles.pathText, { color: palette.textSecondary }]}
          numberOfLines={1}
        >
          {item.destinationPath || item.destinationFolderName}
        </Text>
      </View>

      {showProgress ? (
        <View style={styles.progressWrap}>
          <ProgressBar
            progress={Math.max(0, Math.min(1, item.progress / 100))}
            color={palette.primary}
            style={styles.progressBar}
          />
          <Text style={[styles.progressLabel, { color: palette.textMuted }]}>
            {Math.round(item.progress)}% ({formatBytes(item.bytesUploaded)} /{' '}
            {formatBytes(item.fileSize)})
          </Text>
        </View>
      ) : null}

      {item.errorMessage ? (
        <View
          style={[
            styles.errorBox,
            { backgroundColor: palette.errorContainer },
          ]}
        >
          <Text style={[styles.errorText, { color: palette.error }]}>
            {item.errorMessage}
            {item.retryCount > 0 ? ` (Attempts: ${item.retryCount})` : ''}
          </Text>
        </View>
      ) : null}

      {(canRetry && onRetry) || onRemove ? (
        <View style={styles.actions}>
          {canRetry && onRetry ? (
            <Button
              compact
              mode="contained-tonal"
              icon="refresh"
              onPress={() => onRetry(item.id)}
            >
              Retry
            </Button>
          ) : null}
          {onRemove ? (
            <Button
              compact
              mode="text"
              textColor={palette.textMuted}
              onPress={() => onRemove(item.id)}
            >
              Remove
            </Button>
          ) : null}
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    borderRadius: 18,
    borderWidth: 1,
    padding: 14,
    gap: 10,
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  fileIcon: {
    width: 38,
    height: 38,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  titleBlock: {
    flex: 1,
    gap: 2,
  },
  fileName: {
    fontSize: 15,
    fontWeight: '600',
  },
  metaText: {
    fontSize: 12,
  },
  pathRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    flexWrap: 'nowrap',
  },
  pathText: {
    fontSize: 12,
    flexShrink: 1,
  },
  progressWrap: {
    gap: 4,
  },
  progressBar: {
    height: 6,
    borderRadius: 3,
  },
  progressLabel: {
    fontSize: 11,
  },
  errorBox: {
    borderRadius: 10,
    paddingHorizontal: 10,
    paddingVertical: 7,
  },
  errorText: {
    fontSize: 12,
    lineHeight: 16,
  },
  actions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: 8,
  },
});
