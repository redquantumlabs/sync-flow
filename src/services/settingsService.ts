import { NativeSettings } from '../native/SyncFlowNative';
import type { SyncSettings } from '../types/syncflow';

export const DEFAULT_SYNC_SETTINGS: SyncSettings = {
  autoSyncEnabled: true,
  wifiOnly: true,
  mobileDataAllowed: false,
  batteryFriendly: true,
  maxRetries: 5,
  retryBackoffBaseSeconds: 30,
  backgroundSyncIntervalMinutes: 15,
  notificationsEnabled: true,
  excludedExtensions: ['tmp', 'part', 'crdownload', 'lock'],
  maxFileSizeMb: 512,
  includeHiddenFiles: false,
  deleteRemoteOnLocalDelete: false,
  onboardingCompleted: false,
  themeMode: 'system',
};

export const settingsService = {
  async getSettings(): Promise<SyncSettings> {
    if (!NativeSettings.isAvailable()) {
      return DEFAULT_SYNC_SETTINGS;
    }
    return NativeSettings.module.getSettings();
  },

  async updateSettings(partial: Partial<SyncSettings>): Promise<SyncSettings> {
    if (!NativeSettings.isAvailable()) {
      return { ...DEFAULT_SYNC_SETTINGS, ...partial };
    }
    return NativeSettings.module.updateSettings(partial);
  },
};
