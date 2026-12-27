import { NativeFolders } from '../native/SyncFlowNative';
import type { FolderMapping, LocalFolder } from '../types/syncflow';

export const folderService = {
  async pickLocalFolder(): Promise<LocalFolder | null> {
    return NativeFolders.module.pickLocalFolder();
  },

  async getLocalFolders(): Promise<LocalFolder[]> {
    if (!NativeFolders.isAvailable()) {
      return [];
    }
    return NativeFolders.module.getLocalFolders();
  },

  async removeLocalFolder(folderId: string): Promise<void> {
    return NativeFolders.module.removeLocalFolder(folderId);
  },

  async getFolderMappings(): Promise<FolderMapping[]> {
    if (!NativeFolders.isAvailable()) {
      return [];
    }
    return NativeFolders.module.getFolderMappings();
  },

  async saveFolderMapping(input: {
    localFolderId: string;
    driveFolderId: string;
    driveFolderName: string;
    driveFolderPath: string;
    enabled?: boolean;
  }): Promise<FolderMapping> {
    return NativeFolders.module.saveFolderMapping({
      ...input,
      enabled: input.enabled ?? true,
    });
  },

  async toggleFolderMapping(mappingId: string, enabled: boolean): Promise<FolderMapping> {
    return NativeFolders.module.toggleFolderMapping(mappingId, enabled);
  },

  async setMappingDeleteBehavior(
    mappingId: string,
    enabled: boolean,
  ): Promise<FolderMapping> {
    return NativeFolders.module.setMappingDeleteBehavior(mappingId, enabled);
  },

  async removeFolderMapping(mappingId: string): Promise<void> {
    return NativeFolders.module.removeFolderMapping(mappingId);
  },
};
