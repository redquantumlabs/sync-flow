import React, { useCallback, useEffect, useState } from 'react';
import {
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  ActivityIndicator,
  Button,
  Dialog,
  Portal,
  TextInput,
} from 'react-native-paper';
import { SafeAreaView } from 'react-native-safe-area-context';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { EmptyState } from '../components/EmptyState';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { RootStackParamList } from '../navigation/types';
import { driveService } from '../services/driveService';
import type { DriveFolder } from '../types/syncflow';

type Props = NativeStackScreenProps<
  RootStackParamList,
  'GoogleDriveDestination'
>;

interface BreadcrumbNode {
  id: string;
  name: string;
}

export function GoogleDriveDestinationScreen({ navigation, route }: Props) {
  const { localFolderId, localFolderName } = route.params ?? {};
  const { palette } = useAppTheme();
  const { account, saveMapping } = useSyncFlow();

  const [breadcrumbs, setBreadcrumbs] = useState<BreadcrumbNode[]>([
    { id: 'root', name: 'My Drive' },
  ]);
  const [folders, setFolders] = useState<DriveFolder[]>([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [createVisible, setCreateVisible] = useState(false);
  const [newFolderName, setNewFolderName] = useState('');
  const [creating, setCreating] = useState(false);

  const currentNode = breadcrumbs[breadcrumbs.length - 1];
  const currentPath = breadcrumbs.map((b) => b.name).join(' / ');
  const isConnected = account?.status === 'connected';

  const loadFolders = useCallback(
    async (parentId: string) => {
      if (!isConnected) {
        setLoading(false);
        return;
      }
      setLoading(true);
      setError(null);
      try {
        const list = await driveService.listFolders(parentId);
        setFolders(list);
      } catch (err) {
        setError(
          err instanceof Error
            ? err.message
            : 'Unable to load Google Drive folders.',
        );
      } finally {
        setLoading(false);
      }
    },
    [isConnected],
  );

  useEffect(() => {
    loadFolders(currentNode.id).catch(() => {});
  }, [currentNode.id, loadFolders]);

  const openSubfolder = (folder: DriveFolder) => {
    setBreadcrumbs((prev) => [...prev, { id: folder.id, name: folder.name }]);
  };

  const jumpToBreadcrumb = (index: number) => {
    setBreadcrumbs((prev) => prev.slice(0, index + 1));
  };

  const handleCreateFolder = async () => {
    if (!newFolderName.trim()) {
      return;
    }
    setCreating(true);
    setError(null);
    try {
      const created = await driveService.createFolder(
        newFolderName.trim(),
        currentNode.id,
      );
      setCreateVisible(false);
      setNewFolderName('');
      setFolders((prev) =>
        [...prev, created].sort((a, b) => a.name.localeCompare(b.name)),
      );
    } catch (err) {
      setError(
        err instanceof Error ? err.message : 'Failed to create Drive folder.',
      );
    } finally {
      setCreating(false);
    }
  };

  const handleSelectFolder = async (target: BreadcrumbNode, path: string) => {
    if (!localFolderId) {
      navigation.goBack();
      return;
    }
    setSaving(true);
    setError(null);
    try {
      await saveMapping({
        localFolderId,
        driveFolderId: target.id,
        driveFolderName: target.name,
        driveFolderPath: path,
      });
      navigation.navigate('MainTabs', { screen: 'FolderMapping' });
    } catch (err) {
      setError(
        err instanceof Error ? err.message : 'Failed to save folder mapping.',
      );
    } finally {
      setSaving(false);
    }
  };

  if (!isConnected) {
    return (
      <SafeAreaView
        edges={['bottom']}
        style={[
          styles.screen,
          styles.centered,
          { backgroundColor: palette.background },
        ]}
      >
        <EmptyState
          icon="google-drive"
          title="Google Drive not connected"
          description="Connect your Google account first to browse Drive folders and choose a backup destination."
          actionLabel="Connect Google Drive"
          onAction={() => navigation.navigate('GoogleDriveConnection')}
        />
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView
      edges={['bottom']}
      style={[styles.screen, { backgroundColor: palette.background }]}
    >
      {/* Header Context Banner */}
      <View
        style={[
          styles.topBanner,
          { backgroundColor: palette.surface, borderBottomColor: palette.border },
        ]}
      >
        {localFolderName ? (
          <Text style={[styles.mappingContext, { color: palette.primary }]}>
            Destination for local folder: {localFolderName}
          </Text>
        ) : null}
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.breadcrumbs}
        >
          {breadcrumbs.map((node, index) => (
            <View key={node.id} style={styles.crumbItem}>
              {index > 0 ? (
                <Icon name="chevron-right" size={16} color={palette.textMuted} />
              ) : null}
              <Pressable onPress={() => jumpToBreadcrumb(index)}>
                <Text
                  style={[
                    styles.crumbText,
                    {
                      color:
                        index === breadcrumbs.length - 1
                          ? palette.textPrimary
                          : palette.primary,
                    },
                  ]}
                >
                  {node.name}
                </Text>
              </Pressable>
            </View>
          ))}
        </ScrollView>

        <View style={styles.bannerActions}>
          <Button
            mode="outlined"
            icon="folder-plus-outline"
            compact
            onPress={() => setCreateVisible(true)}
          >
            New Folder
          </Button>
          {localFolderId ? (
            <Button
              mode="contained"
              icon="check"
              compact
              loading={saving}
              disabled={saving}
              onPress={() => handleSelectFolder(currentNode, currentPath)}
            >
              Use "{currentNode.name}"
            </Button>
          ) : null}
        </View>
      </View>

      <ScrollView contentContainerStyle={styles.listContent}>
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

        {loading ? (
          <View style={styles.loadingWrap}>
            <ActivityIndicator size="large" color={palette.primary} />
            <Text style={[styles.loadingText, { color: palette.textSecondary }]}>
              Loading folders from Google Drive...
            </Text>
          </View>
        ) : folders.length === 0 ? (
          <EmptyState
            icon="folder-outline"
            title="No subfolders here"
            description={`"${currentPath}" has no subfolders. You can create a new folder or select "${currentNode.name}" as your destination.`}
            actionLabel={localFolderId ? `Select ${currentNode.name}` : 'Create Folder'}
            onAction={() =>
              localFolderId
                ? handleSelectFolder(currentNode, currentPath)
                : setCreateVisible(true)
            }
          />
        ) : (
          folders.map((folder) => (
            <View
              key={folder.id}
              style={[
                styles.folderRow,
                { backgroundColor: palette.surface, borderColor: palette.border },
              ]}
            >
              <Pressable
                style={styles.folderPressable}
                onPress={() => openSubfolder(folder)}
              >
                <Icon name="folder" size={24} color={palette.primary} />
                <View style={styles.folderCopy}>
                  <Text
                    style={[styles.folderName, { color: palette.textPrimary }]}
                    numberOfLines={1}
                  >
                    {folder.name}
                  </Text>
                  <Text style={[styles.folderHint, { color: palette.textMuted }]}>
                    Tap to open subfolder
                  </Text>
                </View>
              </Pressable>
              {localFolderId ? (
                <Button
                  compact
                  mode="contained-tonal"
                  disabled={saving}
                  onPress={() =>
                    handleSelectFolder(
                      { id: folder.id, name: folder.name },
                      `${currentPath} / ${folder.name}`,
                    )
                  }
                >
                  Select
                </Button>
              ) : (
                <Icon
                  name="chevron-right"
                  size={20}
                  color={palette.textMuted}
                />
              )}
            </View>
          ))
        )}
      </ScrollView>

      <Portal>
        <Dialog
          visible={createVisible}
          onDismiss={() => setCreateVisible(false)}
          style={[
            styles.dialog,
            {
              backgroundColor: palette.surfaceElevated,
              borderColor: palette.border,
            },
          ]}
        >
          <Dialog.Title style={{ color: palette.textPrimary }}>
            New Drive Folder
          </Dialog.Title>
          <Dialog.Content>
            <TextInput
              label="Folder name"
              mode="outlined"
              value={newFolderName}
              onChangeText={setNewFolderName}
              placeholder="e.g. SyncFlow"
              autoFocus
            />
          </Dialog.Content>
          <Dialog.Actions>
            <Button onPress={() => setCreateVisible(false)}>Cancel</Button>
            <Button
              loading={creating}
              disabled={creating || !newFolderName.trim()}
              onPress={handleCreateFolder}
            >
              Create
            </Button>
          </Dialog.Actions>
        </Dialog>
      </Portal>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
  },
  centered: {
    padding: 16,
    justifyContent: 'center',
  },
  topBanner: {
    padding: 14,
    borderBottomWidth: 1,
    gap: 10,
  },
  mappingContext: {
    fontSize: 13,
    fontWeight: '700',
  },
  breadcrumbs: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
  },
  crumbItem: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
  },
  crumbText: {
    fontSize: 13,
    fontWeight: '600',
  },
  bannerActions: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    gap: 10,
  },
  listContent: {
    padding: 16,
    gap: 10,
  },
  errorBox: {
    borderRadius: 12,
    padding: 12,
  },
  errorText: {
    fontSize: 13,
  },
  loadingWrap: {
    paddingVertical: 48,
    alignItems: 'center',
    gap: 12,
  },
  loadingText: {
    fontSize: 13,
  },
  folderRow: {
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 16,
    borderWidth: 1,
    paddingHorizontal: 14,
    paddingVertical: 12,
    gap: 10,
  },
  folderPressable: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  folderCopy: {
    flex: 1,
    gap: 2,
  },
  folderName: {
    fontSize: 15,
    fontWeight: '600',
  },
  folderHint: {
    fontSize: 11,
  },
  dialog: {
    borderRadius: 24,
    borderWidth: 1,
  },
});
