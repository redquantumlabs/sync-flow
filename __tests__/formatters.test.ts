import { darkPalette, lightPalette } from '../src/theme/theme';
import {
  formatBytes,
  formatRelativeTime,
  getSyncStateMeta,
  getUploadStatusMeta,
  parseExtensionsInput,
} from '../src/utils/formatters';

describe('formatters', () => {
  test('formats byte sizes accurately', () => {
    expect(formatBytes(0)).toBe('0 B');
    expect(formatBytes(512)).toBe('512 B');
    expect(formatBytes(1024)).toBe('1.00 KB');
    expect(formatBytes(15 * 1024 * 1024)).toBe('15.0 MB');
  });

  test('formats relative timestamps', () => {
    expect(formatRelativeTime(null)).toBe('Never');
    expect(formatRelativeTime(Date.now() - 10_000)).toBe('Just now');
    expect(formatRelativeTime(Date.now() - 5 * 60_000)).toBe('5m ago');
  });

  test('parses and deduplicates excluded extensions', () => {
    expect(parseExtensionsInput('.TMP, part, .log, tmp,  ')).toEqual([
      'tmp',
      'part',
      'log',
    ]);
  });

  test('maps upload and sync statuses across light and dark palettes', () => {
    expect(getUploadStatusMeta('WAITING_FOR_INTERNET', lightPalette).label).toBe(
      'Waiting for Internet',
    );
    expect(getUploadStatusMeta('FILE_MODIFIED', darkPalette).label).toBe(
      'File Modified',
    );
    expect(getSyncStateMeta('PAUSED_OFFLINE', darkPalette).label).toBe(
      'Waiting for network',
    );
  });
});
