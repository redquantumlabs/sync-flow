import React, { useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { Button, Switch } from 'react-native-paper';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import type { CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { EmptyState } from '../components/EmptyState';
import { StatusBadge } from '../components/StatusBadge';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { MainTabParamList, RootStackParamList } from '../navigation/types';
import { formatRelativeTime } from '../utils/formatters';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'FolderMapping'>,
  NativeStackScreenProps<RootStackParamList>
>;

export function FolderMappingScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const {
    account,
    localFolders,
    mappings,
    settings,
    toggleMapping,
    setMappingDeleteBehavior,
    removeMapping,
    pickLocalFolder,
  } = useSyncFlow();

  const [mappingToDelete, setMappingToDelete] = useState<{
    id: string;
    name: string;
  } | null>(null);
  const [mappingToEnableDelete, setMappingToEnableDelete] = useState<{
    id: string;
    name: string;
  } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const unmappedFolders = localFolders.filter(
    (f) => !mappings.some((m) => m.localFolderId === f.id),
  );

  const handleQuickAddMapping = async () => {
    setError(null);
    if (account?.status !== 'connected') {
      navigation.navigate('GoogleDriveConnection');
      return;
    }
    try {
      const picked = await pickLocalFolder();
      if (picked) {
        navigation.navigate('GoogleDriveDestination', {
          localFolderId: picked.id,
          localFolderName: picked.displayName,
        });
      }
    } catch (err) {
      setError(
        err instanceof Error ? err.message : 'Unable to open folder picker.',
      );
    }
  };

  const confirmDelete = async () => {
    if (!mappingToDelete) {
      return;
    }
    const id = mappingToDelete.id;
    setMappingToDelete(null);
    await removeMapping(id).catch((err) => {
      setError(err instanceof Error ? err.message : 'Failed to delete mapping.');
    });
  };

  return (
    <ScrollView
      style={[styles.screen, { backgroundColor: palette.background }]}
      contentContainerStyle={styles.content}
    >
      <View
        style={[
          styles.topCard,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.topTitle, { color: palette.textPrimary }]}>
          Local to Google Drive Mappings
        </Text>
        <Text style={[styles.topSub, { color: palette.textSecondary }]}>
          Pair each local folder with its target destination in Google Drive.
          Changes inside enabled folders are queued automatically.
        </Text>
        <View style={styles.topBtns}>
          <Button
            mode="contained"
            icon="folder-plus-outline"
            onPress={handleQuickAddMapping}
            style={styles.flexBtn}
          >
            Add & Map Folder
          </Button>
          <Button
            mode="outlined"
            icon="folder-cog-outline"
            onPress={() => navigation.navigate('LocalFolderSelection')}
            style={styles.flexBtn}
          >
            Local Folders ({localFolders.length})
          </Button>
        </View>
      </View>

      {error ? (
        <View
          style={[
            styles.errorBox,
            { backgroundColor: palette.errorContainer },
          ]}
        >
          <Text style={[styles.errorText, { color: palette.error }]}>
            {error}
          </Text>
        </View>
      ) : null}

      {unmappedFolders.length > 0 ? (
        <View
          style={[
            styles.unmappedCard,
            {
              backgroundColor: palette.warningContainer,
              borderColor: palette.border,
            },
          ]}
        >
          <Text style={[styles.unmappedTitle, { color: palette.warning }]}>
            {unmappedFolders.length} Local Folder
            {unmappedFolders.length > 1 ? 's' : ''} Need a Drive Destination
          </Text>
          {unmappedFolders.map((folder) => (
            <View key={folder.id} style={styles.unmappedRow}>
              <Text
                style={[styles.unmappedName, { color: palette.textPrimary }]}
                numberOfLines={1}
              >
                {folder.displayName}
              </Text>
              <Button
                compact
                mode="contained-tonal"
                onPress={() =>
                  navigation.navigate('GoogleDriveDestination', {
                    localFolderId: folder.id,
                    localFolderName: folder.displayName,
                  })
                }
              >
                Choose Drive Folder
              </Button>
            </View>
          ))}
        </View>
      ) : null}

      {mappings.length === 0 ? (
        <EmptyState
          icon="folder-sync-outline"
          title="No folder mappings yet"
          description="Select a local folder on your device and map it to a Google Drive folder to start automatic synchronization."
          actionLabel="Select Local Folder"
          onAction={() => navigation.navigate('LocalFolderSelection')}
        />
      ) : (
        <View style={styles.list}>
          {mappings.map((mapping) => (
            <View
              key={mapping.id}
              style={[
                styles.mappingCard,
                {
                  backgroundColor: palette.surface,
                  borderColor: palette.border,
                },
              ]}
            >
              <View style={styles.mappingHeader}>
                <StatusBadge
                  label={mapping.enabled ? 'Auto-Sync On' : 'Paused'}
                  icon={mapping.enabled ? 'sync' : 'pause-circle-outline'}
                  color={mapping.enabled ? palette.success : palette.textMuted}
                  backgroundColor={
                    mapping.enabled
                      ? palette.successContainer
                      : palette.surfaceVariant
                  }
                />
                <Switch
                  value={mapping.enabled}
                  onValueChange={(val) =>
                    toggleMapping(mapping.id, val).catch(() => {})
                  }
                />
              </View>

              <View style={styles.routeBlock}>
                <View style={styles.endpoint}>
                  <Icon
                    name="cellphone-folder"
                    size={18}
                    color={palette.primary}
                  />
                  <View style={styles.endpointCopy}>
                    <Text
                      style={[
                        styles.endpointTitle,
                        { color: palette.textPrimary },
                      ]}
                    >
                      {mapping.localName}
                    </Text>
                    <Text
                      style={[
                        styles.endpointPath,
                        { color: palette.textMuted },
                      ]}
                      numberOfLines={1}
                    >
                      {mapping.localPath}
                    </Text>
                  </View>
                </View>

                <View style={styles.arrowWrap}>
                  <Icon
                    name="arrow-down"
                    size={16}
                    color={palette.textMuted}
                  />
                </View>

                <View style={styles.endpoint}>
                  <Icon
                    name="google-drive"
                    size={18}
                    color={palette.secondary}
                  />
                  <View style={styles.endpointCopy}>
                    <Text
                      style={[
                        styles.endpointTitle,
                        { color: palette.textPrimary },
                      ]}
                    >
                      {mapping.driveFolderName}
                    </Text>
                    <Text
                      style={[
                        styles.endpointPath,
                        { color: palette.textMuted },
                      ]}
                      numberOfLines={1}
                    >
                      {mapping.driveFolderPath}
                    </Text>
                  </View>
                </View>
              </View>

              <View style={styles.deleteOptionRow}>
                <View style={styles.deleteOptionCopy}>
                  <Text
                    style={[
                      styles.deleteOptionTitle,
                      { color: palette.textPrimary },
                    ]}
                  >
                    Delete from Drive on local delete
                  </Text>
                  <Text
                    style={[
                      styles.deleteOptionSub,
                      { color: palette.textMuted },
                    ]}
                  >
                    {settings.deleteRemoteOnLocalDelete
                      ? 'Enabled globally for all folders in Sync Settings'
                      : mapping.deleteRemoteOnLocalDelete
                      ? 'Trashes Drive copy when local file is deleted in this folder'
                      : 'Keep Drive backups when local files are deleted'}
                  </Text>
                </View>
                <Switch
                  disabled={settings.deleteRemoteOnLocalDelete}
                  value={
                    settings.deleteRemoteOnLocalDelete ||
                    mapping.deleteRemoteOnLocalDelete
                  }
                  onValueChange={(val) => {
                    if (val) {
                      setMappingToEnableDelete({
                        id: mapping.id,
                        name: mapping.localName,
                      });
                    } else {
                      setMappingDeleteBehavior(mapping.id, false).catch(() => {});
                    }
                  }}
                />
              </View>

              <View style={styles.mappingFooter}>
                <Text style={[styles.footerMeta, { color: palette.textMuted }]}>
                  {mapping.uploadedCount} uploaded • {mapping.pendingCount}{' '}
                  pending • Synced {formatRelativeTime(mapping.lastSyncedAt)}
                </Text>
                <View style={styles.footerActions}>
                  <Button
                    compact
                    mode="text"
                    onPress={() =>
                      navigation.navigate('GoogleDriveDestination', {
                        localFolderId: mapping.localFolderId,
                        localFolderName: mapping.localName,
                      })
                    }
                  >
                    Change Drive
                  </Button>
                  <Button
                    compact
                    mode="text"
                    textColor={palette.error}
                    onPress={() =>
                      setMappingToDelete({
                        id: mapping.id,
                        name: mapping.localName,
                      })
                    }
                  >
                    Remove
                  </Button>
                </View>
              </View>
            </View>
          ))}
        </View>
      )}

      <ConfirmDialog
        visible={Boolean(mappingToDelete)}
        title="Remove Folder Mapping?"
        message={`Stop syncing "${mappingToDelete?.name ?? ''}"? Already uploaded files remain safe on Google Drive.`}
        confirmLabel="Remove"
        destructive
        onConfirm={confirmDelete}
        onCancel={() => setMappingToDelete(null)}
      />

      <ConfirmDialog
        visible={Boolean(mappingToEnableDelete)}
        title="Enable Drive Deletion for Folder?"
        message={`When enabled for "${mappingToEnableDelete?.name ?? ''}", deleting a local file inside this folder will also move its backed-up Google Drive copy to trash during synchronization.`}
        confirmLabel="Enable"
        destructive
        onConfirm={() => {
          const target = mappingToEnableDelete;
          setMappingToEnableDelete(null);
          if (target) {
            setMappingDeleteBehavior(target.id, true).catch(() => {});
          }
        }}
        onCancel={() => setMappingToEnableDelete(null)}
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
    paddingBottom: 28,
  },
  topCard: {
    borderRadius: 20,
    borderWidth: 1,
    padding: 16,
    gap: 10,
  },
  topTitle: {
    fontSize: 17,
    fontWeight: '700',
  },
  topSub: {
    fontSize: 13,
    lineHeight: 19,
  },
  topBtns: {
    flexDirection: 'row',
    gap: 10,
    marginTop: 4,
  },
  flexBtn: {
    flex: 1,
    borderRadius: 12,
  },
  errorBox: {
    borderRadius: 12,
    padding: 12,
  },
  errorText: {
    fontSize: 13,
  },
  unmappedCard: {
    borderRadius: 16,
    borderWidth: 1,
    padding: 14,
    gap: 8,
  },
  unmappedTitle: {
    fontSize: 13,
    fontWeight: '700',
  },
  unmappedRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  unmappedName: {
    flex: 1,
    fontSize: 14,
    fontWeight: '600',
  },
  list: {
    gap: 12,
  },
  mappingCard: {
    borderRadius: 18,
    borderWidth: 1,
    padding: 14,
    gap: 12,
  },
  mappingHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  routeBlock: {
    gap: 6,
  },
  endpoint: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  endpointCopy: {
    flex: 1,
    gap: 2,
  },
  endpointTitle: {
    fontSize: 15,
    fontWeight: '700',
  },
  endpointPath: {
    fontSize: 12,
  },
  arrowWrap: {
    paddingLeft: 1,
  },
  deleteOptionRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: '#94A3B833',
    paddingTop: 10,
  },
  deleteOptionCopy: {
    flex: 1,
    gap: 2,
  },
  deleteOptionTitle: {
    fontSize: 13,
    fontWeight: '600',
  },
  deleteOptionSub: {
    fontSize: 11,
    lineHeight: 15,
  },
  mappingFooter: {
    gap: 6,
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: '#94A3B833',
    paddingTop: 10,
  },
  footerMeta: {
    fontSize: 12,
  },
  footerActions: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: 8,
  },
});
