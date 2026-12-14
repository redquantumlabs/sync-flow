import type { NavigatorScreenParams } from '@react-navigation/native';

export type MainTabParamList = {
  HomeDashboard: undefined;
  FolderMapping: undefined;
  UploadActivity: undefined;
  SynchronizationSettings: undefined;
};

export type RootStackParamList = {
  Splash: undefined;
  Onboarding: undefined;
  MainTabs: NavigatorScreenParams<MainTabParamList> | undefined;
  GoogleDriveConnection: undefined;
  LocalFolderSelection: undefined;
  GoogleDriveDestination: {
    localFolderId?: string;
    localFolderName?: string;
  };
  FailedUploads: undefined;
  AccountSettings: undefined;
};
