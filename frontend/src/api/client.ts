// Centralized Axios HTTP client for both Customer Portal and Backoffice Portal.
// All monetary values from the backend are exchanged as Decimal Strings (never JS numbers)
// to avoid floating-point precision issues.
import axios from 'axios';

const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL?.trim() || 'http://localhost:8080';

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 10_000, // 10s client timeout aligned with backend bounded retries.
  headers: {
    'Content-Type': 'application/json',
  },
});

// Generate a fresh UUIDv4 Idempotency-Key for every new user confirmation click.
// Re-use the same key ONLY when retrying the exact same uncertain network request.
export function generateIdempotencyKey(): string {
  return crypto.randomUUID();
}

// Format an ISO-8601 UTC timestamp from the backend into Vietnam local time (Asia/Ho_Chi_Minh).
export function formatVietnamTime(utcIsoString: string): string {
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh',
    dateStyle: 'short',
    timeStyle: 'medium',
  }).format(new Date(utcIsoString));
}

// Format a VND Decimal String (e.g. "50000") for display without converting to floating-point.
export function formatVnd(decimalString: string): string {
  const normalized = decimalString.trim();
  if (!/^-?\d+$/.test(normalized)) {
    return `${normalized} VND`;
  }
  const formatted = normalized.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  return `${formatted} VND`;
}

export interface SystemInfoResponse {
  service: string;
  simulated: boolean;
  currency: string;
  displayTimezone: string;
  serverTimeUtc: string;
}

// Slice 0 health/info probe proving live Frontend -> Backend connectivity.
export async function fetchSystemInfo(): Promise<SystemInfoResponse> {
  const { data } = await apiClient.get<SystemInfoResponse>('/api/v1/system/info');
  return data;
}
