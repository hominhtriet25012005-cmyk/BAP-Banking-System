// HTTP Client dùng chung (Axios) cho cả Cổng Khách Hàng và Cổng Quản Trị.
// Mọi số tiền trao đổi với Backend đều là chuỗi số (Decimal String), tuyệt đối không dùng kiểu `number` để tránh sai số dấu phẩy động.
import axios, { AxiosError } from 'axios';

const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL?.trim() || 'http://localhost:8080';

// Khóa lưu trữ JWT Access Token ngắn hạn trong sessionStorage (Release 1 không dùng Refresh Token).
export const AUTH_TOKEN_STORAGE_KEY = 'bap_bank_access_token';

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 10_000, // Timeout 10 giây phía client để khớp với cơ chế retry có giới hạn ở Backend.
  headers: {
    'Content-Type': 'application/json',
  },
});

// Tự động đính kèm header `Authorization: Bearer <token>` vào mọi request khi người dùng đã đăng nhập.
apiClient.interceptors.request.use((config) => {
  const token = sessionStorage.getItem(AUTH_TOKEN_STORAGE_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Sinh mã Idempotency-Key (UUIDv4) mới tinh cho mỗi lần người dùng bấm xác nhận giao dịch mới.
// Chỉ dùng lại key cũ khi thử lại đúng lệnh vừa bị rớt mạng/chưa rõ kết quả.
export function generateIdempotencyKey(): string {
  return crypto.randomUUID();
}

// Đổi chuỗi thời gian chuẩn quốc tế UTC từ Backend sang giờ Việt Nam (Asia/Ho_Chi_Minh) để hiển thị.
export function formatVietnamTime(utcIsoString: string): string {
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh',
    dateStyle: 'short',
    timeStyle: 'medium',
  }).format(new Date(utcIsoString));
}

// Định dạng chuỗi số tiền VND (ví dụ "50000" -> "50.000 VND") trực tiếp trên chuỗi, không ép kiểu sang số thực.
export function formatVnd(decimalString: string): string {
  const normalized = decimalString.trim();
  if (!/^-?\d+$/.test(normalized)) {
    return `${normalized} VND`;
  }
  const formatted = normalized.replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  return `${formatted} VND`;
}

// Khuôn JSON báo lỗi chuẩn RFC 9457 (Problem Details) do GlobalExceptionHandler của Spring Boot trả về.
export interface ProblemDetailResponse {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  errorCode?: string;
  timestamp?: string;
  errors?: Record<string, string>;
}

// Dịch các mã lỗi nghiệp vụ (`errorCode`) từ Backend sang thông báo tiếng Việt thân thiện cho người dùng.
export function extractApiErrorMessage(error: unknown): string {
  if (error instanceof AxiosError) {
    const data = error.response?.data as ProblemDetailResponse | undefined;
    switch (data?.errorCode) {
      case 'INVALID_CREDENTIALS':
        return 'Email hoặc mật khẩu không đúng.';
      case 'EMAIL_ALREADY_EXISTS':
        return 'Email này đã được đăng ký. Vui lòng dùng email khác.';
      case 'ACCESS_DENIED':
        return 'Bạn không có quyền thực hiện thao tác này.';
      case 'UNAUTHORIZED':
        return 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
      case 'VALIDATION_ERROR':
        if (data.errors && Object.keys(data.errors).length > 0) {
          return Object.values(data.errors).join(' · ');
        }
        return 'Dữ liệu nhập chưa hợp lệ. Vui lòng kiểm tra lại.';
      default:
        if (data?.detail) return data.detail;
    }
    if (!error.response) {
      return 'Không kết nối được tới máy chủ Backend (localhost:8080).';
    }
  }
  return 'Đã có lỗi xảy ra. Vui lòng thử lại.';
}

export interface SystemInfoResponse {
  service: string;
  simulated: boolean;
  currency: string;
  displayTimezone: string;
  serverTimeUtc: string;
}

export interface AuthenticatedPrincipal {
  userId: number;
  email: string;
  role: 'CUSTOMER' | 'ADMIN';
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: AuthenticatedPrincipal;
}

export interface RegisterRequest {
  email: string;
  password: string;
  fullName: string;
  phoneNumber?: string;
}

export interface RegisterResponse {
  userId: number;
  customerId: number;
  email: string;
  fullName: string;
  role: string;
}

export interface CustomerSummary {
  customerId: number;
  userId: number;
  email: string;
  fullName: string;
  phoneNumber: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface UpdateProfileRequest {
  fullName: string;
  phoneNumber?: string;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export async function fetchSystemInfo(): Promise<SystemInfoResponse> {
  const { data } = await apiClient.get<SystemInfoResponse>('/api/v1/system/info');
  return data;
}

export async function loginApi(payload: LoginRequest): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/api/v1/auth/login', payload);
  return data;
}

export async function registerCustomerApi(payload: RegisterRequest): Promise<RegisterResponse> {
  const { data } = await apiClient.post<RegisterResponse>('/api/v1/auth/register', payload);
  return data;
}

export async function fetchMeApi(): Promise<AuthenticatedPrincipal> {
  const { data } = await apiClient.get<AuthenticatedPrincipal>('/api/v1/auth/me');
  return data;
}

export async function fetchMyProfileApi(): Promise<CustomerSummary> {
  const { data } = await apiClient.get<CustomerSummary>('/api/v1/customers/me');
  return data;
}

export async function updateMyProfileApi(payload: UpdateProfileRequest): Promise<CustomerSummary> {
  const { data } = await apiClient.patch<CustomerSummary>('/api/v1/customers/me', payload);
  return data;
}

export async function fetchAdminCustomersApi(
  query: string,
  page: number,
  size: number
): Promise<PageResponse<CustomerSummary>> {
  const { data } = await apiClient.get<PageResponse<CustomerSummary>>('/api/v1/admin/customers', {
    params: { query: query.trim() || undefined, page, size },
  });
  return data;
}
