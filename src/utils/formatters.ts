import type { SyncFlowPalette } from '../theme/theme';
import type { SyncState, UploadStatus } from '../types/syncflow';

export function formatBytes(bytes: number | null | undefined): string {
  if (bytes === null || bytes === undefined || Number.isNaN(bytes) || bytes < 0) {
    return '0 B';
  }
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  const units = ['KB', 'MB', 'GB', 'TB'];
  let value = bytes / 1024;
  let unitIndex = 0;
  while (value >= 1024 && unitIndex < units.length - 1) {
    value /= 1024;
    unitIndex += 1;
  }
  return `${value >= 10 ? value.toFixed(1) : value.toFixed(2)} ${units[unitIndex]}`;
}

export function formatRelativeTime(timestamp: number | null | undefined): string {
  if (!timestamp) {
    return 'Never';
  }
  const diffMs = Date.now() - timestamp;
  if (diffMs < 60_000) {
    return 'Just now';
  }
  const mins = Math.floor(diffMs / 60_000);
  if (mins < 60) {
    return `${mins}m ago`;
  }
  const hours = Math.floor(mins / 60);
  if (hours < 24) {
    return `${hours}h ago`;
  }
  const days = Math.floor(hours / 24);
  if (days < 7) {
    return `${days}d ago`;
  }
  return new Date(timestamp).toLocaleDateString();
}

export function formatClockTime(timestamp: number): string {
  const date = new Date(timestamp);
  const hours24 = date.getHours();
  const period = hours24 >= 12 ? 'PM' : 'AM';
  const hours12 = hours24 % 12 || 12;
  const mins = String(date.getMinutes()).padStart(2, '0');
  const hrs = String(hours12).padStart(2, '0');
  return `${hrs}:${mins} ${period}`;
}

export function formatRelativeTimeWithClock(
  timestamp: number | null | undefined,
): string {
  if (!timestamp) {
    return 'Never';
  }
  const clock = formatClockTime(timestamp);
  const diffMs = Math.max(0, Date.now() - timestamp);
  if (diffMs < 60_000) {
    return `Just now (${clock})`;
  }
  const mins = Math.floor(diffMs / 60_000);
  if (mins < 60) {
    return `${mins} ${mins === 1 ? 'minute' : 'minutes'} ago (${clock})`;
  }
  const hours = Math.floor(mins / 60);
  if (hours < 24) {
    return `${hours} ${hours === 1 ? 'hour' : 'hours'} ago (${clock})`;
  }
  const days = Math.floor(hours / 24);
  if (days < 7) {
    return `${days} ${days === 1 ? 'day' : 'days'} ago (${clock})`;
  }
  return `${new Date(timestamp).toLocaleDateString()} (${clock})`;
}

export function formatTimestamp(timestamp: number | null | undefined): string {
  if (!timestamp) {
    return '—';
  }
  return new Date(timestamp).toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export interface StatusMeta {
  label: string;
  icon: string;
  color: string;
  bgColor: string;
}

export function getUploadStatusMeta(
  status: UploadStatus,
  palette: SyncFlowPalette,
): StatusMeta {
  switch (status) {
    case 'UPLOADED':
      return {
        label: 'Uploaded',
        icon: 'check-circle-outline',
        color: palette.success,
        bgColor: palette.successContainer,
      };
    case 'UPLOADING':
      return {
        label: 'Uploading',
        icon: 'cloud-upload-outline',
        color: palette.info,
        bgColor: palette.infoContainer,
      };
    case 'PENDING':
      return {
        label: 'Pending',
        icon: 'clock-outline',
        color: palette.warning,
        bgColor: palette.warningContainer,
      };
    case 'WAITING_FOR_INTERNET':
      return {
        label: 'Waiting for Internet',
        icon: 'wifi-off',
        color: palette.offline,
        bgColor: palette.offlineContainer,
      };
    case 'FILE_MODIFIED':
      return {
        label: 'File Modified',
        icon: 'file-edit-outline',
        color: palette.info,
        bgColor: palette.infoContainer,
      };
    case 'FAILED':
    default:
      return {
        label: 'Failed',
        icon: 'alert-circle-outline',
        color: palette.error,
        bgColor: palette.errorContainer,
      };
  }
}

export function getSyncStateMeta(
  state: SyncState,
  palette: SyncFlowPalette,
): StatusMeta {
  switch (state) {
    case 'SYNCING':
      return {
        label: 'Synchronizing',
        icon: 'sync',
        color: palette.info,
        bgColor: palette.infoContainer,
      };
    case 'SCANNING':
      return {
        label: 'Scanning folders',
        icon: 'folder-search-outline',
        color: palette.info,
        bgColor: palette.infoContainer,
      };
    case 'PAUSED_OFFLINE':
      return {
        label: 'Waiting for network',
        icon: 'wifi-off',
        color: palette.offline,
        bgColor: palette.offlineContainer,
      };
    case 'AUTH_EXPIRED':
      return {
        label: 'Reconnect Google Drive',
        icon: 'account-alert-outline',
        color: palette.error,
        bgColor: palette.errorContainer,
      };
    case 'ERROR':
      return {
        label: 'Attention needed',
        icon: 'alert-circle-outline',
        color: palette.error,
        bgColor: palette.errorContainer,
      };
    case 'IDLE':
    default:
      return {
        label: 'Up to date',
        icon: 'check-decagram-outline',
        color: palette.success,
        bgColor: palette.successContainer,
      };
  }
}

export function parseExtensionsInput(raw: string): string[] {
  return Array.from(
    new Set(
      raw
        .split(',')
        .map((item) => item.trim().toLowerCase().replace(/^\.+/, ''))
        .filter(Boolean),
    ),
  );
}
