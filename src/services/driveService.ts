import { NativeDrive } from '../native/SyncFlowNative';
import type { DriveFolder } from '../types/syncflow';

export const driveService = {
  async listFolders(parentId: string | null = 'root'): Promise<DriveFolder[]> {
    return NativeDrive.module.listFolders(parentId);
  },

  async createFolder(name: string, parentId: string | null = 'root'): Promise<DriveFolder> {
    const trimmed = name.trim();
    if (!trimmed) {
      throw new Error('Folder name cannot be empty.');
    }
    return NativeDrive.module.createFolder(trimmed, parentId);
  },

  async getStorageQuota(): Promise<{ usedBytes: number; limitBytes: number }> {
    return NativeDrive.module.getStorageQuota();
  },
};
