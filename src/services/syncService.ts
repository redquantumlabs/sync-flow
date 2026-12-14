import { NativeSync } from '../native/SyncFlowNative';
import type {
  NetworkStatus,
  SyncDashboardStats,
  UploadItem,
  UploadStatus,
} from '../types/syncflow';

const DEFAULT_STATS: SyncDashboardStats = {
  connectionStatus: 'disconnected',
  accountEmail: null,
  monitoredFoldersCount: 0,
  totalUploadedCount: 0,
  pendingCount: 0,
  uploadingCount: 0,
  failedCount: 0,
  waitingInternetCount: 0,
  lastSyncAt: null,
  syncState: 'IDLE',
  currentFileName: null,
  currentProgress: 0,
  lastError: null,
};

const DEFAULT_NETWORK: NetworkStatus = {
  isConnected: true,
  isWifi: true,
  isMetered: false,
  typeLabel: 'Unknown',
};

export const syncService = {
  async getDashboardStats(): Promise<SyncDashboardStats> {
    if (!NativeSync.isAvailable()) {
      return DEFAULT_STATS;
    }
    return NativeSync.module.getDashboardStats();
  },

  async getUploadActivity(statusFilter: UploadStatus | null = null): Promise<UploadItem[]> {
    if (!NativeSync.isAvailable()) {
      return [];
    }
    return NativeSync.module.getUploadActivity(statusFilter);
  },

  async getFailedUploads(): Promise<UploadItem[]> {
    if (!NativeSync.isAvailable()) {
      return [];
    }
    return NativeSync.module.getFailedUploads();
  },

  async syncNow(): Promise<void> {
    return NativeSync.module.syncNow();
  },

  async retryUpload(itemId: string): Promise<void> {
    return NativeSync.module.retryUpload(itemId);
  },

  async retryAllFailed(): Promise<void> {
    return NativeSync.module.retryAllFailed();
  },

  async removeUploadItem(itemId: string): Promise<void> {
    return NativeSync.module.removeUploadItem(itemId);
  },

  async clearCompletedHistory(): Promise<void> {
    return NativeSync.module.clearCompletedHistory();
  },

  async getNetworkStatus(): Promise<NetworkStatus> {
    if (!NativeSync.isAvailable()) {
      return DEFAULT_NETWORK;
    }
    return NativeSync.module.getNetworkStatus();
  },

  async ensureNotificationPermission(): Promise<boolean> {
    if (!NativeSync.isAvailable()) {
      return true;
    }
    return NativeSync.module.ensureNotificationPermission();
  },

  async sendTestNotification(): Promise<boolean> {
    if (!NativeSync.isAvailable()) {
      return false;
    }
    return NativeSync.module.sendTestNotification();
  },
};
