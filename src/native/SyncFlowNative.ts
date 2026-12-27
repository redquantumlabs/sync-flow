import { DeviceEventEmitter, NativeModules, type EmitterSubscription } from 'react-native';
import type {
  AppBuildInfo,
  DriveAccount,
  DriveFolder,
  FolderMapping,
  LocalFolder,
  NetworkStatus,
  SyncDashboardStats,
  SyncSettings,
  UploadItem,
} from '../types/syncflow';

interface NativeAuthModule {
  connectGoogleAccount(): Promise<DriveAccount>;
  disconnectGoogleAccount(): Promise<void>;
  getConnectedAccount(): Promise<DriveAccount | null>;
  refreshTokenIfNeeded(): Promise<DriveAccount | null>;
  getAppBuildInfo(): Promise<AppBuildInfo>;
}

interface NativeDriveModule {
  listFolders(parentId: string | null): Promise<DriveFolder[]>;
  createFolder(name: string, parentId: string | null): Promise<DriveFolder>;
  getStorageQuota(): Promise<{ usedBytes: number; limitBytes: number }>;
}

interface NativeFolderModule {
  pickLocalFolder(): Promise<LocalFolder | null>;
  getLocalFolders(): Promise<LocalFolder[]>;
  removeLocalFolder(folderId: string): Promise<void>;
  getFolderMappings(): Promise<FolderMapping[]>;
  saveFolderMapping(input: {
    localFolderId: string;
    driveFolderId: string;
    driveFolderName: string;
    driveFolderPath: string;
    enabled: boolean;
  }): Promise<FolderMapping>;
  toggleFolderMapping(mappingId: string, enabled: boolean): Promise<FolderMapping>;
  setMappingDeleteBehavior(mappingId: string, enabled: boolean): Promise<FolderMapping>;
  removeFolderMapping(mappingId: string): Promise<void>;
}

interface NativeSyncModule {
  getDashboardStats(): Promise<SyncDashboardStats>;
  getUploadActivity(statusFilter: string | null): Promise<UploadItem[]>;
  getFailedUploads(): Promise<UploadItem[]>;
  syncNow(): Promise<void>;
  retryUpload(itemId: string): Promise<void>;
  retryAllFailed(): Promise<void>;
  removeUploadItem(itemId: string): Promise<void>;
  clearCompletedHistory(): Promise<void>;
  getNetworkStatus(): Promise<NetworkStatus>;
  ensureNotificationPermission(): Promise<boolean>;
  sendTestNotification(): Promise<boolean>;
}

interface NativeSettingsModule {
  getSettings(): Promise<SyncSettings>;
  updateSettings(partial: Partial<SyncSettings>): Promise<SyncSettings>;
}

export const SYNCFLOW_EVENTS = {
  STATE_CHANGED: 'SyncFlowStateChanged',
  NETWORK_CHANGED: 'SyncFlowNetworkChanged',
  AUTH_CHANGED: 'SyncFlowAuthChanged',
} as const;

export function subscribeNativeEvent<T>(
  eventName: string,
  handler: (payload: T) => void,
): EmitterSubscription {
  return DeviceEventEmitter.addListener(eventName, handler);
}

function getModule<T>(name: string): T {
  const mod = NativeModules[name];
  if (!mod) {
    throw new Error(
      `Native module "${name}" is not available. Please rebuild the Android app.`,
    );
  }
  return mod as T;
}

export const NativeAuth = {
  isAvailable: (): boolean => Boolean(NativeModules.SyncFlowAuth),
  get module(): NativeAuthModule {
    return getModule<NativeAuthModule>('SyncFlowAuth');
  },
};

export const NativeDrive = {
  isAvailable: (): boolean => Boolean(NativeModules.SyncFlowDrive),
  get module(): NativeDriveModule {
    return getModule<NativeDriveModule>('SyncFlowDrive');
  },
};

export const NativeFolders = {
  isAvailable: (): boolean => Boolean(NativeModules.SyncFlowFolders),
  get module(): NativeFolderModule {
    return getModule<NativeFolderModule>('SyncFlowFolders');
  },
};

export const NativeSync = {
  isAvailable: (): boolean => Boolean(NativeModules.SyncFlowSync),
  get module(): NativeSyncModule {
    return getModule<NativeSyncModule>('SyncFlowSync');
  },
};

export const NativeSettings = {
  isAvailable: (): boolean => Boolean(NativeModules.SyncFlowSettings),
  get module(): NativeSettingsModule {
    return getModule<NativeSettingsModule>('SyncFlowSettings');
  },
};
