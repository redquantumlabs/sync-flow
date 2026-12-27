export type ThemeMode = 'system' | 'light' | 'dark';

export type ConnectionStatus = 'disconnected' | 'connected' | 'expired' | 'error';

export type SyncState =
  | 'IDLE'
  | 'SCANNING'
  | 'SYNCING'
  | 'PAUSED_OFFLINE'
  | 'AUTH_EXPIRED'
  | 'ERROR';

export type UploadStatus =
  | 'PENDING'
  | 'UPLOADING'
  | 'UPLOADED'
  | 'FAILED'
  | 'WAITING_FOR_INTERNET'
  | 'FILE_MODIFIED';

export interface DriveAccount {
  email: string;
  displayName: string;
  photoUrl?: string | null;
  status: ConnectionStatus;
  lastError?: string | null;
  connectedAt?: number | null;
  storageUsedBytes?: number | null;
  storageLimitBytes?: number | null;
}

export interface LocalFolder {
  id: string;
  treeUri: string;
  displayName: string;
  readablePath: string;
  persistedAt: number;
  lastScanAt?: number | null;
  fileCount: number;
  totalBytes: number;
  hasPermission: boolean;
}

export interface DriveFolder {
  id: string;
  name: string;
  parentId?: string | null;
  modifiedTime?: string | null;
}

export interface FolderMapping {
  id: string;
  localFolderId: string;
  localUri: string;
  localName: string;
  localPath: string;
  driveFolderId: string;
  driveFolderName: string;
  driveFolderPath: string;
  enabled: boolean;
  deleteRemoteOnLocalDelete: boolean;
  createdAt: number;
  lastSyncedAt?: number | null;
  uploadedCount: number;
  pendingCount: number;
}

export interface UploadItem {
  id: string;
  mappingId: string;
  localUri: string;
  fileName: string;
  relativePath: string;
  mimeType: string;
  fileSize: number;
  lastModified: number;
  contentHash?: string | null;
  sourceFolderName: string;
  destinationFolderId: string;
  destinationFolderName: string;
  destinationPath: string;
  remoteFileId?: string | null;
  status: UploadStatus;
  progress: number;
  bytesUploaded: number;
  errorMessage?: string | null;
  errorCode?: string | null;
  retryCount: number;
  nextRetryAt?: number | null;
  createdAt: number;
  updatedAt: number;
  uploadedAt?: number | null;
}

export interface SyncSettings {
  autoSyncEnabled: boolean;
  wifiOnly: boolean;
  mobileDataAllowed: boolean;
  batteryFriendly: boolean;
  maxRetries: number;
  retryBackoffBaseSeconds: number;
  backgroundSyncIntervalMinutes: number;
  notificationsEnabled: boolean;
  excludedExtensions: string[];
  maxFileSizeMb: number;
  includeHiddenFiles: boolean;
  deleteRemoteOnLocalDelete: boolean;
  onboardingCompleted: boolean;
  themeMode: ThemeMode;
}

export interface NetworkStatus {
  isConnected: boolean;
  isWifi: boolean;
  isMetered: boolean;
  typeLabel: string;
}

export interface SyncDashboardStats {
  connectionStatus: ConnectionStatus;
  accountEmail?: string | null;
  monitoredFoldersCount: number;
  totalUploadedCount: number;
  pendingCount: number;
  uploadingCount: number;
  failedCount: number;
  waitingInternetCount: number;
  lastSyncAt?: number | null;
  syncState: SyncState;
  currentFileName?: string | null;
  currentProgress: number;
  lastError?: string | null;
}

export interface AppBuildInfo {
  appName: string;
  packageName: string;
  versionName: string;
  versionCode: number;
  isDebug: boolean;
}
