import { NativeModules } from 'react-native';
import { driveService } from '../src/services/driveService';
import { folderService } from '../src/services/folderService';
import { DEFAULT_SYNC_SETTINGS, settingsService } from '../src/services/settingsService';
import { syncService } from '../src/services/syncService';

describe('services native bridge integration', () => {
  afterEach(() => {
    delete NativeModules.SyncFlowDrive;
    delete NativeModules.SyncFlowFolders;
    delete NativeModules.SyncFlowSettings;
  });

  test('settingsService returns safe defaults when native module is absent in Jest', async () => {
    const settings = await settingsService.getSettings();
    expect(settings).toEqual(DEFAULT_SYNC_SETTINGS);
    expect(settings.deleteRemoteOnLocalDelete).toBe(false);
  });

  test('syncService returns safe empty stats when native module is absent in Jest', async () => {
    const stats = await syncService.getDashboardStats();
    expect(stats.syncState).toBe('IDLE');
    expect(stats.monitoredFoldersCount).toBe(0);
  });

  test('driveService trims folder names and rejects blank folder creation', async () => {
    const createFolder = jest.fn().mockResolvedValue({ id: '123', name: 'Work' });
    NativeModules.SyncFlowDrive = {
      listFolders: jest.fn(),
      createFolder,
      getStorageQuota: jest.fn(),
    };

    await expect(driveService.createFolder('   ', 'root')).rejects.toThrow(
      'Folder name cannot be empty.',
    );

    const created = await driveService.createFolder('  Work  ', 'root');
    expect(createFolder).toHaveBeenCalledWith('Work', 'root');
    expect(created.name).toBe('Work');
  });

  test('folderService updates per-folder deletion behavior', async () => {
    const setMappingDeleteBehavior = jest.fn().mockResolvedValue({
      id: 'map-1',
      deleteRemoteOnLocalDelete: true,
    });
    NativeModules.SyncFlowFolders = {
      setMappingDeleteBehavior,
    };

    const updated = await folderService.setMappingDeleteBehavior('map-1', true);
    expect(setMappingDeleteBehavior).toHaveBeenCalledWith('map-1', true);
    expect(updated.deleteRemoteOnLocalDelete).toBe(true);
  });
});
