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
      case 'ACCOUNT_FROZEN':
        return 'Tài khoản đang bị khóa (FROZEN), không thể thực hiện giao dịch.';
      case 'LIMIT_EXCEEDED':
        return 'Số tiền nằm ngoài hạn mức Release 1 (tối thiểu 1.000 VND, tối đa 50.000.000 VND).';
      case 'INSUFFICIENT_FUNDS':
        return 'Số dư tài khoản không đủ để thực hiện giao dịch.';
      case 'IDEMPOTENCY_KEY_CONFLICT':
        return 'Mã chống trùng (Idempotency-Key) bị dùng lại với nội dung giao dịch khác.';
      case 'IDEMPOTENCY_KEY_EXPIRED':
        return 'Mã chống trùng (Idempotency-Key) đã quá hạn 24 giờ. Vui lòng thao tác lại.';
      case 'INVALID_ACCOUNT_STATUS_TRANSITION':
        return 'Tài khoản đã ở đúng trạng thái này rồi.';
      case 'SAME_ACCOUNT_TRANSFER':
        return 'Không thể chuyển tiền sang chính tài khoản nguồn của bạn.';
      case 'RESOURCE_NOT_FOUND':
        return 'Không tìm thấy số tài khoản hoặc tài nguyên yêu cầu. Vui lòng kiểm tra lại.';
      case 'ALREADY_REVERSED':
        return 'Giao dịch này đã được hoàn tác trước đó.';
      case 'TRANSACTION_STATUS_UNKNOWN':
        return 'Chưa xác định được trạng thái giao dịch do lỗi tạm thời. Vui lòng kiểm tra lại số dư.';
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

// Kiểu dữ liệu tài khoản ngân hàng (số dư `balance` luôn là Decimal String, không dùng number).
export interface AccountSummary {
  accountId: number;
  customerId: number;
  accountNumber: string;
  currency: string;
  status: 'ACTIVE' | 'FROZEN';
  balance: string;
  createdAt: string;
  updatedAt: string;
}

export interface OpenAccountResponse {
  accountId: number;
  accountNumber: string;
  currency: string;
  status: 'ACTIVE' | 'FROZEN';
  balance: string;
  createdAt: string;
}

export interface DepositRequest {
  targetAccountId: number;
  amount: string; // Bắt buộc truyền chuỗi số nguyên VND (ví dụ "150000"), không truyền JSON number.
  description?: string;
}

export interface DepositResponse {
  transactionId: number;
  referenceCode: string;
  type: string;
  targetAccountId: number;
  amount: string;
  currency: string;
  targetBalanceAfter: string;
  createdAt: string;
}

// Khách hàng tự mở tài khoản thanh toán VND mới (Backend tự tạo luôn sổ cái + balance_projection = 0).
export async function openAccountApi(): Promise<OpenAccountResponse> {
  const { data } = await apiClient.post<OpenAccountResponse>('/api/v1/accounts');
  return data;
}

// Lấy danh sách tài khoản và số dư của chính khách hàng đang đăng nhập.
export async function fetchMyAccountsApi(): Promise<AccountSummary[]> {
  const { data } = await apiClient.get<AccountSummary[]>('/api/v1/accounts');
  return data;
}

// Admin xem toàn bộ danh sách tài khoản khách hàng (có lọc theo trạng thái và số tài khoản).
export async function fetchAdminAccountsApi(
  status: string,
  accountNumber: string,
  page: number,
  size: number
): Promise<PageResponse<AccountSummary>> {
  const { data } = await apiClient.get<PageResponse<AccountSummary>>('/api/v1/admin/accounts', {
    params: {
      status: status || undefined,
      accountNumber: accountNumber.trim() || undefined,
      page,
      size,
    },
  });
  return data;
}

// Admin khóa (FROZEN) hoặc mở khóa (ACTIVE) tài khoản kèm lý do bắt buộc để ghi Audit đồng bộ.
export async function updateAdminAccountStatusApi(
  accountId: number,
  status: 'ACTIVE' | 'FROZEN',
  reason: string
): Promise<AccountSummary> {
  const { data } = await apiClient.patch<AccountSummary>(
    `/api/v1/admin/accounts/${accountId}/status`,
    { status, reason }
  );
  return data;
}

export interface TransferRequest {
  sourceAccountId: number;
  targetAccountNumber: string; // Số tài khoản người nhận (ví dụ "BAP0123456789").
  amount: string; // Bắt buộc là Decimal String nguyên dương VND (ví dụ "120000"), không dùng number.
  description?: string;
}

export interface TransferResponse {
  transactionId: number;
  referenceCode: string;
  type: string;
  sourceAccountId: number;
  targetAccountId: number;
  targetAccountNumber: string;
  amount: string;
  currency: string;
  sourceBalanceAfter: string;
  createdAt: string;
}

// Khách hàng thực hiện Chuyển tiền nội bộ VND.
// Bắt buộc truyền header `Idempotency-Key` (UUIDv4 mới cho mỗi lần bấm xác nhận).
export async function transferApi(
  payload: TransferRequest,
  idempotencyKey: string
): Promise<TransferResponse> {
  const { data } = await apiClient.post<TransferResponse>('/api/v1/transactions/transfers', payload, {
    headers: {
      'Idempotency-Key': idempotencyKey,
    },
  });
  return data;
}

// Admin thực hiện Nạp tiền mô phỏng qua sổ cái kép (DEBIT SIMULATED_CASH / CREDIT khách hàng).
// Bắt buộc truyền header `Idempotency-Key` (UUIDv4 mới cho mỗi lần bấm xác nhận).
export async function adminDepositApi(
  payload: DepositRequest,
  idempotencyKey: string
): Promise<DepositResponse> {
  const { data } = await apiClient.post<DepositResponse>(
    '/api/v1/admin/transactions/deposits',
    payload,
    {
      headers: {
        'Idempotency-Key': idempotencyKey,
      },
    }
  );
  return data;
}

// =========================================================================
// Slice 4: API Tra cứu Lịch sử giao dịch, Sổ cái kép (Ledger) & Audit Log
// =========================================================================

// Thông tin tóm tắt 1 giao dịch nghiệp vụ (DEPOSIT / TRANSFER / REVERSAL).
// Số tiền `amount` luôn là Decimal String nguyên dương VND.
export interface TransactionSummary {
  transactionId: number;
  referenceCode: string;
  type: 'DEPOSIT' | 'TRANSFER' | 'REVERSAL' | string;
  sourceAccountId: number | null;
  targetAccountId: number;
  amount: string;
  currency: string;
  status: string;
  description: string | null;
  initiatedByUserId: number;
  reversedTransactionId: number | null;
  createdAt: string;
}

// Tham số lọc lịch sử giao dịch dùng chung cho cả Customer và Admin.
export interface TransactionQueryParams {
  accountId?: number;
  type?: string;
  from?: string;
  to?: string;
  page: number;
  size: number;
}

// Lấy danh sách giao dịch phân trang: Customer chỉ thấy giao dịch liên quan tài khoản của mình; Admin thấy toàn hệ thống.
export async function fetchTransactionsApi(
  params: TransactionQueryParams
): Promise<PageResponse<TransactionSummary>> {
  const { data } = await apiClient.get<PageResponse<TransactionSummary>>('/api/v1/transactions', {
    params: {
      accountId: params.accountId || undefined,
      type: params.type || undefined,
      from: params.from || undefined,
      to: params.to || undefined,
      page: params.page,
      size: params.size,
    },
  });
  return data;
}

// Tra cứu chi tiết 1 giao dịch theo mã (Customer tra cứu giao dịch không thuộc sở hữu sẽ nhận 404 chống dò ID).
export async function fetchTransactionDetailApi(
  transactionId: number
): Promise<TransactionSummary> {
  const { data } = await apiClient.get<TransactionSummary>(
    `/api/v1/transactions/${transactionId}`
  );
  return data;
}

// Thông tin tóm tắt 1 chứng từ sổ cái (Journal) trong bảng `journal`.
export interface JournalSummary {
  journalId: number;
  businessTxId: number;
  journalType: 'DEPOSIT' | 'TRANSFER' | 'REVERSAL' | string;
  reversalOfJournalId: number | null;
  description: string | null;
  postedAt: string;
}

// Chi tiết từng dòng hạch toán Nợ/Có (Posting) thuộc 1 chứng từ Journal.
export interface PostingLineSummary {
  postingId: number;
  lineNo: number;
  ledgerAccountId: number;
  ledgerAccountCode: string;
  accountType: string;
  side: 'DEBIT' | 'CREDIT' | string;
  amount: string;
  createdAt: string;
}

// Thông tin đầy đủ của 1 chứng từ Journal kèm danh sách các dòng Nợ/Có (tổng DEBIT luôn bằng tổng CREDIT).
export interface JournalDetail extends JournalSummary {
  postings: PostingLineSummary[];
}

// Kết quả đối soát cân bằng sổ cái kép giữa SIMULATED_CASH và tổng số dư tài khoản khách hàng.
export interface ReconciliationResponse {
  balanced: boolean;
  simulatedCashBalance: string;
  totalCustomerBalances: string;
  discrepancies: string[];
}

// Admin tra cứu danh sách chứng từ sổ cái kép (có lọc theo loại chứng từ và phân trang).
export async function fetchAdminJournalsApi(
  type: string,
  page: number,
  size: number
): Promise<PageResponse<JournalSummary>> {
  const { data } = await apiClient.get<PageResponse<JournalSummary>>(
    '/api/v1/admin/ledger/journals',
    {
      params: {
        type: type || undefined,
        page,
        size,
      },
    }
  );
  return data;
}

// Admin xem chi tiết 1 chứng từ Journal cùng đầy đủ các dòng hạch toán DEBIT / CREDIT.
export async function fetchAdminJournalDetailApi(journalId: number): Promise<JournalDetail> {
  const { data } = await apiClient.get<JournalDetail>(
    `/api/v1/admin/ledger/journals/${journalId}`
  );
  return data;
}

// Admin chạy đối soát sổ cái kép theo thời gian thực để kiểm chứng toàn vẹn tài chính.
export async function fetchAdminReconciliationApi(): Promise<ReconciliationResponse> {
  const { data } = await apiClient.get<ReconciliationResponse>(
    '/api/v1/admin/ledger/reconciliation'
  );
  return data;
}

// Bản ghi Nhật ký Kiểm toán (Audit Log) phục vụ truy vết bảo mật và giao dịch tài chính.
export interface AuditLogSummary {
  auditId: number;
  actorUserId: number | null;
  actorRole: string;
  action: string;
  targetType: string;
  targetId: string;
  outcome: 'SUCCESS' | 'FAILURE' | string;
  requestIp: string | null;
  metadata: Record<string, unknown> | null;
  occurredAt: string;
}

// Admin tra cứu Nhật ký Kiểm toán (có lọc theo mã hành động, kết quả và phân trang).
export async function fetchAdminAuditLogsApi(
  action: string,
  outcome: string,
  page: number,
  size: number
): Promise<PageResponse<AuditLogSummary>> {
  const { data } = await apiClient.get<PageResponse<AuditLogSummary>>('/api/v1/admin/audit-logs', {
    params: {
      action: action.trim() || undefined,
      outcome: outcome || undefined,
      page,
      size,
    },
  });
  return data;
}
