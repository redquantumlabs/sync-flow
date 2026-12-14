import { NativeAuth } from '../native/SyncFlowNative';
import type { AppBuildInfo, DriveAccount } from '../types/syncflow';

export const authService = {
  async connect(): Promise<DriveAccount> {
    return NativeAuth.module.connectGoogleAccount();
  },

  async disconnect(): Promise<void> {
    return NativeAuth.module.disconnectGoogleAccount();
  },

  async getConnectedAccount(): Promise<DriveAccount | null> {
    if (!NativeAuth.isAvailable()) {
      return null;
    }
    return NativeAuth.module.getConnectedAccount();
  },

  async refreshIfNeeded(): Promise<DriveAccount | null> {
    return NativeAuth.module.refreshTokenIfNeeded();
  },

  async getBuildInfo(): Promise<AppBuildInfo> {
    if (!NativeAuth.isAvailable()) {
      return {
        appName: 'SyncFlow',
        packageName: 'com.rql.syncflow',
        versionName: '1.0',
        versionCode: 1,
        isDebug: false,
      };
    }
    return NativeAuth.module.getAppBuildInfo();
  },
};
