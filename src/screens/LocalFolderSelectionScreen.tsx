import React, { useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { Button } from 'react-native-paper';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Icon from 'react-native-vector-icons/MaterialCommunityIcons';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { EmptyState } from '../components/EmptyState';
import { StatusBadge } from '../components/StatusBadge';
import { useAppTheme } from '../context/ThemeContext';
import { useSyncFlow } from '../hooks/useSyncFlow';
import type { RootStackParamList } from '../navigation/types';
import { formatBytes } from '../utils/formatters';

type Props = NativeStackScreenProps<
  RootStackParamList,
  'LocalFolderSelection'
>;

export function LocalFolderSelectionScreen({ navigation }: Props) {
  const { palette } = useAppTheme();
  const insets = useSafeAreaInsets();
  const { localFolders, mappings, pickLocalFolder, removeLocalFolder } =
    useSyncFlow();

  const [picking, setPicking] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [folderToRemove, setFolderToRemove] = useState<{
    id: string;
    name: string;
  } | null>(null);

  const handleAddFolder = async () => {
    setError(null);
    setPicking(true);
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
        err instanceof Error ? err.message : 'Unable to select local folder.',
      );
    } finally {
      setPicking(false);
    }
  };

  const confirmDelete = async () => {
    if (!folderToRemove) {
      return;
    }
    const targetId = folderToRemove.id;
    setFolderToRemove(null);
    await removeLocalFolder(targetId).catch((err) => {
      setError(
        err instanceof Error ? err.message : 'Failed to remove local folder.',
      );
    });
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
          styles.infoCard,
          { backgroundColor: palette.surface, borderColor: palette.border },
        ]}
      >
        <Text style={[styles.infoTitle, { color: palette.textPrimary }]}>
          Android Storage Access Framework (SAF)
        </Text>
        <Text style={[styles.infoCopy, { color: palette.textSecondary }]}>
          Choose folders like Documents, Downloads, Pictures, Videos, or any
          custom folder. SyncFlow requests persistent access only to the folders
          you select.
        </Text>
        <Button
          mode="contained"
          icon="folder-plus-outline"
          loading={picking}
          disabled={picking}
          onPress={handleAddFolder}
          style={styles.addBtn}
          contentStyle={styles.addBtnContent}
        >
          Add Local Folder
        </Button>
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

      {localFolders.length === 0 ? (
        <EmptyState
          icon="folder-open-outline"
          title="No local folders added"
          description="Tap Add Local Folder above to open Android’s native folder picker and select folders to back up."
        />
      ) : (
        <View style={styles.list}>
          {localFolders.map((folder) => {
            const linkedMapping = mappings.find(
              (m) => m.localFolderId === folder.id,
            );
            return (
              <View
                key={folder.id}
                style={[
                  styles.folderCard,
                  {
                    backgroundColor: palette.surface,
                    borderColor: palette.border,
                  },
                ]}
              >
                <View style={styles.folderTop}>
                  <View
                    style={[
                      styles.folderIcon,
                      { backgroundColor: palette.primaryContainer },
                    ]}
                  >
                    <Icon
                      name="folder-outline"
                      size={22}
                      color={palette.primary}
                    />
                  </View>
                  <View style={styles.folderMeta}>
                    <Text
                      style={[
                        styles.folderName,
                        { color: palette.textPrimary },
                      ]}
                    >
                      {folder.displayName}
                    </Text>
                    <Text
                      style={[
                        styles.folderPath,
                        { color: palette.textSecondary },
                      ]}
                      numberOfLines={2}
                    >
                      {folder.readablePath}
                    </Text>
                    <Text
                      style={[styles.folderStats, { color: palette.textMuted }]}
                    >
                      {folder.fileCount} files • {formatBytes(folder.totalBytes)}
                    </Text>
                  </View>
                </View>

                <View style={styles.folderFooter}>
                  <StatusBadge
                    label={
                      !folder.hasPermission
                        ? 'Permission Lost'
                        : linkedMapping
                        ? `Mapped: ${linkedMapping.driveFolderName}`
                        : 'Unmapped'
                    }
                    icon={
                      !folder.hasPermission
                        ? 'shield-alert-outline'
                        : linkedMapping
                        ? 'google-drive'
                        : 'link-variant-off'
                    }
                    color={
                      !folder.hasPermission
                        ? palette.error
                        : linkedMapping
                        ? palette.success
                        : palette.warning
                    }
                    backgroundColor={
                      !folder.hasPermission
                        ? palette.errorContainer
                        : linkedMapping
                        ? palette.successContainer
                        : palette.warningContainer
                    }
                  />

                  <View style={styles.footerBtns}>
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
                      {linkedMapping ? 'Change Drive' : 'Select Drive'}
                    </Button>
                    <Button
                      compact
                      mode="text"
                      textColor={palette.error}
                      onPress={() =>
                        setFolderToRemove({
                          id: folder.id,
                          name: folder.displayName,
                        })
                      }
                    >
                      Remove
                    </Button>
                  </View>
                </View>
              </View>
            );
          })}
        </View>
      )}

      <ConfirmDialog
        visible={Boolean(folderToRemove)}
        title="Remove Local Folder?"
        message={`Stop monitoring "${folderToRemove?.name ?? ''}" and remove its folder mapping? Existing backups in Google Drive will not be deleted.`}
        confirmLabel="Remove"
        destructive
        onConfirm={confirmDelete}
        onCancel={() => setFolderToRemove(null)}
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
  infoCard: {
    borderRadius: 20,
    borderWidth: 1,
    padding: 16,
    gap: 10,
  },
  infoTitle: {
    fontSize: 16,
    fontWeight: '700',
  },
  infoCopy: {
    fontSize: 13,
    lineHeight: 19,
  },
  addBtn: {
    marginTop: 4,
    borderRadius: 12,
  },
  addBtnContent: {
    height: 46,
  },
  errorBox: {
    borderRadius: 12,
    padding: 12,
  },
  errorText: {
    fontSize: 13,
  },
  list: {
    gap: 12,
  },
  folderCard: {
    borderRadius: 18,
    borderWidth: 1,
    padding: 14,
    gap: 12,
  },
  folderTop: {
    flexDirection: 'row',
    gap: 12,
    alignItems: 'flex-start',
  },
  folderIcon: {
    width: 42,
    height: 42,
    borderRadius: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  folderMeta: {
    flex: 1,
    gap: 3,
  },
  folderName: {
    fontSize: 16,
    fontWeight: '700',
  },
  folderPath: {
    fontSize: 12,
  },
  folderStats: {
    fontSize: 12,
  },
  folderFooter: {
    gap: 10,
  },
  footerBtns: {
    flexDirection: 'row',
    justifyContent: 'flex-end',
    gap: 8,
  },
});
