import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { AppState } from 'react-native';
import {
  SYNCFLOW_EVENTS,
  subscribeNativeEvent,
} from '../native/SyncFlowNative';
import { authService } from '../services/authService';
import { folderService } from '../services/folderService';
import { DEFAULT_SYNC_SETTINGS, settingsService } from '../services/settingsService';
import { syncService } from '../services/syncService';
import type {
  AppBuildInfo,
  DriveAccount,
  FolderMapping,
  LocalFolder,
  NetworkStatus,
  SyncDashboardStats,
  SyncSettings,
  UploadItem,
} from '../types/syncflow';

interface SyncFlowContextValue {
  initialized: boolean;
  isBusy: boolean;
  account: DriveAccount | null;
  localFolders: LocalFolder[];
  mappings: FolderMapping[];
  stats: SyncDashboardStats;
  uploads: UploadItem[];
  failedUploads: UploadItem[];
  settings: SyncSettings;
  network: NetworkStatus;
  buildInfo: AppBuildInfo;
  refreshAll: () => Promise<void>;
  connectAccount: () => Promise<DriveAccount>;
  disconnectAccount: () => Promise<void>;
  pickLocalFolder: () => Promise<LocalFolder | null>;
  removeLocalFolder: (folderId: string) => Promise<void>;
  saveMapping: (input: {
    localFolderId: string;
    driveFolderId: string;
    driveFolderName: string;
    driveFolderPath: string;
  }) => Promise<FolderMapping>;
  toggleMapping: (mappingId: string, enabled: boolean) => Promise<void>;
  setMappingDeleteBehavior: (mappingId: string, enabled: boolean) => Promise<void>;
  removeMapping: (mappingId: string) => Promise<void>;
  syncNow: () => Promise<void>;
  retryUpload: (itemId: string) => Promise<void>;
  retryAllFailed: () => Promise<void>;
  removeUploadItem: (itemId: string) => Promise<void>;
  clearCompletedHistory: () => Promise<void>;
  updateSettings: (partial: Partial<SyncSettings>) => Promise<SyncSettings>;
}

const INITIAL_STATS: SyncDashboardStats = {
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

const INITIAL_NETWORK: NetworkStatus = {
  isConnected: true,
  isWifi: true,
  isMetered: false,
  typeLabel: 'Checking...',
};

const INITIAL_BUILD_INFO: AppBuildInfo = {
  appName: 'SyncFlow',
  packageName: 'com.rql.syncflow',
  versionName: '1.0',
  versionCode: 1,
  isDebug: false,
};

const SyncFlowContext = createContext<SyncFlowContextValue | null>(null);

export function SyncFlowProvider({ children }: { children: React.ReactNode }) {
  const [initialized, setInitialized] = useState(false);
  const [isBusy, setIsBusy] = useState(false);
  const [account, setAccount] = useState<DriveAccount | null>(null);
  const [localFolders, setLocalFolders] = useState<LocalFolder[]>([]);
  const [mappings, setMappings] = useState<FolderMapping[]>([]);
  const [stats, setStats] = useState<SyncDashboardStats>(INITIAL_STATS);
  const [uploads, setUploads] = useState<UploadItem[]>([]);
  const [failedUploads, setFailedUploads] = useState<UploadItem[]>([]);
  const [settings, setSettings] = useState<SyncSettings>(DEFAULT_SYNC_SETTINGS);
  const [network, setNetwork] = useState<NetworkStatus>(INITIAL_NETWORK);
  const [buildInfo, setBuildInfo] = useState<AppBuildInfo>(INITIAL_BUILD_INFO);

  const refreshingRef = useRef(false);

  const refreshSyncState = useCallback(async () => {
    const [nextStats, nextUploads, nextFailed, nextMappings, nextFolders] =
      await Promise.all([
        syncService.getDashboardStats(),
        syncService.getUploadActivity(null),
        syncService.getFailedUploads(),
        folderService.getFolderMappings(),
        folderService.getLocalFolders(),
      ]);
    setStats(nextStats);
    setUploads(nextUploads);
    setFailedUploads(nextFailed);
    setMappings(nextMappings);
    setLocalFolders(nextFolders);
  }, []);

  const refreshAll = useCallback(async () => {
    if (refreshingRef.current) {
      return;
    }
    refreshingRef.current = true;
    try {
      const [
        nextAccount,
        nextSettings,
        nextNetwork,
        nextBuildInfo,
      ] = await Promise.all([
        authService.getConnectedAccount(),
        settingsService.getSettings(),
        syncService.getNetworkStatus(),
        authService.getBuildInfo(),
      ]);
      setAccount(nextAccount);
      setSettings(nextSettings);
      setNetwork(nextNetwork);
      setBuildInfo(nextBuildInfo);
      await refreshSyncState();
    } finally {
      refreshingRef.current = false;
      setInitialized(true);
    }
  }, [refreshSyncState]);

  useEffect(() => {
    refreshAll().catch(() => {
      setInitialized(true);
    });
  }, [refreshAll]);

  useEffect(() => {
    const subState = subscribeNativeEvent<SyncDashboardStats | undefined>(
      SYNCFLOW_EVENTS.STATE_CHANGED,
      () => {
        refreshSyncState().catch(() => {});
      },
    );
    const subNetwork = subscribeNativeEvent<NetworkStatus>(
      SYNCFLOW_EVENTS.NETWORK_CHANGED,
      (nextNet) => {
        if (nextNet) {
          setNetwork(nextNet);
        }
        refreshSyncState().catch(() => {});
      },
    );
    const subAuth = subscribeNativeEvent<DriveAccount | null>(
      SYNCFLOW_EVENTS.AUTH_CHANGED,
      (nextAcc) => {
        setAccount(nextAcc ?? null);
        refreshSyncState().catch(() => {});
      },
    );
    const appStateSub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        refreshAll().catch(() => {});
      }
    });

    return () => {
      subState.remove();
      subNetwork.remove();
      subAuth.remove();
      appStateSub.remove();
    };
  }, [refreshAll, refreshSyncState]);

  const connectAccount = useCallback(async () => {
    setIsBusy(true);
    try {
      const connected = await authService.connect();
      setAccount(connected);
      await refreshSyncState();
      return connected;
    } finally {
      setIsBusy(false);
    }
  }, [refreshSyncState]);

  const disconnectAccount = useCallback(async () => {
    setIsBusy(true);
    try {
      await authService.disconnect();
      setAccount(null);
      await refreshSyncState();
    } finally {
      setIsBusy(false);
    }
  }, [refreshSyncState]);

  const pickLocalFolder = useCallback(async () => {
    const picked = await folderService.pickLocalFolder();
    if (picked) {
      await refreshSyncState();
    }
    return picked;
  }, [refreshSyncState]);

  const removeLocalFolder = useCallback(
    async (folderId: string) => {
      await folderService.removeLocalFolder(folderId);
      await refreshSyncState();
    },
    [refreshSyncState],
  );

  const saveMapping = useCallback(
    async (input: {
      localFolderId: string;
      driveFolderId: string;
      driveFolderName: string;
      driveFolderPath: string;
    }) => {
      const saved = await folderService.saveFolderMapping(input);
      await refreshSyncState();
      return saved;
    },
    [refreshSyncState],
  );

  const toggleMapping = useCallback(
    async (mappingId: string, enabled: boolean) => {
      await folderService.toggleFolderMapping(mappingId, enabled);
      await refreshSyncState();
    },
    [refreshSyncState],
  );

  const setMappingDeleteBehavior = useCallback(
    async (mappingId: string, enabled: boolean) => {
      await folderService.setMappingDeleteBehavior(mappingId, enabled);
      await refreshSyncState();
    },
    [refreshSyncState],
  );

  const removeMapping = useCallback(
    async (mappingId: string) => {
      await folderService.removeFolderMapping(mappingId);
      await refreshSyncState();
    },
    [refreshSyncState],
  );

  const syncNow = useCallback(async () => {
    await syncService.syncNow();
    await refreshSyncState();
  }, [refreshSyncState]);

  const retryUpload = useCallback(
    async (itemId: string) => {
      await syncService.retryUpload(itemId);
      await refreshSyncState();
    },
    [refreshSyncState],
  );

  const retryAllFailed = useCallback(async () => {
    await syncService.retryAllFailed();
    await refreshSyncState();
  }, [refreshSyncState]);

  const removeUploadItem = useCallback(
    async (itemId: string) => {
      await syncService.removeUploadItem(itemId);
      await refreshSyncState();
    },
    [refreshSyncState],
  );

  const clearCompletedHistory = useCallback(async () => {
    await syncService.clearCompletedHistory();
    await refreshSyncState();
  }, [refreshSyncState]);

  const updateSettings = useCallback(
    async (partial: Partial<SyncSettings>) => {
      const updated = await settingsService.updateSettings(partial);
      setSettings(updated);
      await refreshSyncState();
      return updated;
    },
    [refreshSyncState],
  );

  const value = useMemo<SyncFlowContextValue>(
    () => ({
      initialized,
      isBusy,
      account,
      localFolders,
      mappings,
      stats,
      uploads,
      failedUploads,
      settings,
      network,
      buildInfo,
      refreshAll,
      connectAccount,
      disconnectAccount,
      pickLocalFolder,
      removeLocalFolder,
      saveMapping,
      toggleMapping,
      setMappingDeleteBehavior,
      removeMapping,
      syncNow,
      retryUpload,
      retryAllFailed,
      removeUploadItem,
      clearCompletedHistory,
      updateSettings,
    }),
    [
      initialized,
      isBusy,
      account,
      localFolders,
      mappings,
      stats,
      uploads,
      failedUploads,
      settings,
      network,
      buildInfo,
      refreshAll,
      connectAccount,
      disconnectAccount,
      pickLocalFolder,
      removeLocalFolder,
      saveMapping,
      toggleMapping,
      setMappingDeleteBehavior,
      removeMapping,
      syncNow,
      retryUpload,
      retryAllFailed,
      removeUploadItem,
      clearCompletedHistory,
      updateSettings,
    ],
  );

  return (
    <SyncFlowContext.Provider value={value}>{children}</SyncFlowContext.Provider>
  );
}

export function useSyncFlowContext(): SyncFlowContextValue {
  const ctx = useContext(SyncFlowContext);
  if (!ctx) {
    throw new Error('useSyncFlowContext must be used inside SyncFlowProvider');
  }
  return ctx;
}
