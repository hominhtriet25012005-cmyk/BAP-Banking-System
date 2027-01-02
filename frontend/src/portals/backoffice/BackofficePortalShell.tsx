// Khung giao diện Cổng Quản Trị sau khi đăng nhập (Release 1 đầy đủ: Slice 1 → Slice 4).
// Gồm 5 tab: (1) Quản lý Tài khoản & Nạp tiền mô phỏng, (2) Danh sách Khách hàng,
// (3) Lịch sử Giao dịch toàn hệ thống, (4) Sổ cái kép (Ledger) & Đối soát, và (5) Nhật ký Kiểm toán (Audit Log).
import { useState, type FormEvent } from 'react';
import { Link as RouterLink, Navigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  AppBar,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Container,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  MenuItem,
  Stack,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TablePagination,
  TableRow,
  Tabs,
  TextField,
  Toolbar,
  Typography,
} from '@mui/material';
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined';
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined';
import {
  adminDepositApi,
  extractApiErrorMessage,
  fetchAdminAccountsApi,
  fetchAdminAuditLogsApi,
  fetchAdminCustomersApi,
  fetchAdminJournalDetailApi,
  fetchAdminJournalsApi,
  fetchAdminReconciliationApi,
  fetchTransactionsApi,
  formatVietnamTime,
  formatVnd,
  generateIdempotencyKey,
  updateAdminAccountStatusApi,
  type AccountSummary,
} from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { BackendStatusBadge } from '../../components/BackendStatusBadge';

export function BackofficePortalShell() {
  const { user, isLoadingSession, logout } = useAuth();
  const queryClient = useQueryClient();

  // Tab 0: Tài khoản, Tab 1: Khách hàng, Tab 2: Giao dịch, Tab 3: Sổ cái & Đối soát, Tab 4: Audit Log
  const [activeTab, setActiveTab] = useState(0);

  // Bộ lọc & phân trang bảng Tài khoản
  const [statusFilter, setStatusFilter] = useState('');
  const [accountNumberInput, setAccountNumberInput] = useState('');
  const [appliedAccountNumber, setAppliedAccountNumber] = useState('');
  const [accountPage, setAccountPage] = useState(0);
  const [accountRowsPerPage, setAccountRowsPerPage] = useState(10);

  // Bộ lọc & phân trang bảng Khách hàng
  const [customerSearchInput, setCustomerSearchInput] = useState('');
  const [appliedCustomerQuery, setAppliedCustomerQuery] = useState('');
  const [customerPage, setCustomerPage] = useState(0);
  const [customerRowsPerPage, setCustomerRowsPerPage] = useState(10);

  // Bộ lọc & phân trang bảng Lịch sử Giao dịch toàn hệ thống (Slice 4)
  const [txTypeFilter, setTxTypeFilter] = useState('');
  const [txAccountIdInput, setTxAccountIdInput] = useState('');
  const [appliedTxAccountId, setAppliedTxAccountId] = useState('');
  const [txPage, setTxPage] = useState(0);
  const [txRowsPerPage, setTxRowsPerPage] = useState(10);

  // Bộ lọc, phân trang & Dialog chi tiết Sổ cái kép (Slice 4)
  const [journalTypeFilter, setJournalTypeFilter] = useState('');
  const [journalPage, setJournalPage] = useState(0);
  const [journalRowsPerPage, setJournalRowsPerPage] = useState(10);
  const [selectedJournalId, setSelectedJournalId] = useState<number | null>(null);

  // Bộ lọc & phân trang bảng Nhật ký Kiểm toán Audit Log (Slice 4)
  const [auditActionInput, setAuditActionInput] = useState('');
  const [appliedAuditAction, setAppliedAuditAction] = useState('');
  const [auditOutcomeFilter, setAuditOutcomeFilter] = useState('');
  const [auditPage, setAuditPage] = useState(0);
  const [auditRowsPerPage, setAuditRowsPerPage] = useState(15);

  // Thông báo thao tác Admin (nạp tiền / khóa mở khóa)
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);

  // Dialog Nạp tiền mô phỏng
  const [depositAccount, setDepositAccount] = useState<AccountSummary | null>(null);
  const [depositAmount, setDepositAmount] = useState('100000');
  const [depositDescription, setDepositDescription] = useState('Nap tien mo phong tu Backoffice');

  // Dialog Khóa / Mở khóa tài khoản
  const [statusTargetAccount, setStatusTargetAccount] = useState<AccountSummary | null>(null);
  const [statusReason, setStatusReason] = useState('');

  const accountsQuery = useQuery({
    queryKey: ['admin-accounts', statusFilter, appliedAccountNumber, accountPage, accountRowsPerPage],
    queryFn: () =>
      fetchAdminAccountsApi(statusFilter, appliedAccountNumber, accountPage, accountRowsPerPage),
    enabled: user?.role === 'ADMIN',
  });

  const customersQuery = useQuery({
    queryKey: ['admin-customers', appliedCustomerQuery, customerPage, customerRowsPerPage],
    queryFn: () =>
      fetchAdminCustomersApi(appliedCustomerQuery, customerPage, customerRowsPerPage),
    enabled: user?.role === 'ADMIN' && activeTab === 1,
  });

  // Tab 2: Lịch sử giao dịch toàn hệ thống (dùng chung endpoint GET /api/v1/transactions với quyền ADMIN).
  const parsedTxAccountId =
    appliedTxAccountId.trim() && /^\d+$/.test(appliedTxAccountId.trim())
      ? Number(appliedTxAccountId.trim())
      : undefined;

  const transactionsQuery = useQuery({
    queryKey: ['admin-transactions', txTypeFilter, parsedTxAccountId, txPage, txRowsPerPage],
    queryFn: () =>
      fetchTransactionsApi({
        type: txTypeFilter || undefined,
        accountId: parsedTxAccountId,
        page: txPage,
        size: txRowsPerPage,
      }),
    enabled: user?.role === 'ADMIN' && activeTab === 2,
  });

  // Tab 3: Danh sách chứng từ sổ cái kép (Journal) và kết quả Đối soát thời gian thực.
  const journalsQuery = useQuery({
    queryKey: ['admin-ledger-journals', journalTypeFilter, journalPage, journalRowsPerPage],
    queryFn: () => fetchAdminJournalsApi(journalTypeFilter, journalPage, journalRowsPerPage),
    enabled: user?.role === 'ADMIN' && activeTab === 3,
  });

  const reconciliationQuery = useQuery({
    queryKey: ['admin-ledger-reconciliation'],
    queryFn: fetchAdminReconciliationApi,
    enabled: user?.role === 'ADMIN' && activeTab === 3,
  });

  // Tải chi tiết các dòng DEBIT/CREDIT (posting) khi Admin mở Dialog 1 chứng từ Journal cụ thể.
  const journalDetailQuery = useQuery({
    queryKey: ['admin-ledger-journal-detail', selectedJournalId],
    queryFn: () => fetchAdminJournalDetailApi(selectedJournalId!),
    enabled: user?.role === 'ADMIN' && selectedJournalId !== null,
  });

  // Tab 4: Nhật ký Kiểm toán (Audit Log) toàn hệ thống.
  const auditLogsQuery = useQuery({
    queryKey: [
      'admin-audit-logs',
      appliedAuditAction,
      auditOutcomeFilter,
      auditPage,
      auditRowsPerPage,
    ],
    queryFn: () =>
      fetchAdminAuditLogsApi(appliedAuditAction, auditOutcomeFilter, auditPage, auditRowsPerPage),
    enabled: user?.role === 'ADMIN' && activeTab === 4,
  });

  // Nạp tiền mô phỏng: mỗi lần bấm xác nhận sinh 1 Idempotency-Key (UUIDv4) mới theo quy tắc ADR-003.
  const depositMutation = useMutation({
    mutationFn: async (input: { accountId: number; amount: string; description: string }) => {
      const idempotencyKey = generateIdempotencyKey();
      const response = await adminDepositApi(
        {
          targetAccountId: input.accountId,
          amount: input.amount,
          description: input.description || undefined,
        },
        idempotencyKey
      );
      return { response, idempotencyKey };
    },
    onSuccess: ({ response, idempotencyKey }) => {
      setActionError(null);
      setActionSuccess(
        `Nạp thành công ${formatVnd(response.amount)} vào tài khoản #${response.targetAccountId} ` +
          `→ Số dư mới: ${formatVnd(response.targetBalanceAfter)} (Mã GD: ${response.referenceCode} · Key: ${idempotencyKey.slice(0, 8)}...)`
      );
      setDepositAccount(null);
      // Làm mới cả bảng tài khoản, giao dịch, sổ cái, đối soát và audit log sau khi nạp tiền.
      queryClient.invalidateQueries({ queryKey: ['admin-accounts'] });
      queryClient.invalidateQueries({ queryKey: ['admin-transactions'] });
      queryClient.invalidateQueries({ queryKey: ['admin-ledger-journals'] });
      queryClient.invalidateQueries({ queryKey: ['admin-ledger-reconciliation'] });
      queryClient.invalidateQueries({ queryKey: ['admin-audit-logs'] });
    },
    onError: (err) => {
      setActionSuccess(null);
      setActionError(extractApiErrorMessage(err));
    },
  });

  // Khóa (FROZEN) hoặc Mở khóa (ACTIVE) tài khoản kèm lý do bắt buộc để ghi Audit đồng bộ.
  const statusMutation = useMutation({
    mutationFn: (input: { accountId: number; nextStatus: 'ACTIVE' | 'FROZEN'; reason: string }) =>
      updateAdminAccountStatusApi(input.accountId, input.nextStatus, input.reason),
    onSuccess: (updated) => {
      setActionError(null);
      setActionSuccess(
        `Đã chuyển tài khoản ${updated.accountNumber} sang trạng thái ${updated.status}.`
      );
      setStatusTargetAccount(null);
      setStatusReason('');
      queryClient.invalidateQueries({ queryKey: ['admin-accounts'] });
      queryClient.invalidateQueries({ queryKey: ['admin-audit-logs'] });
    },
    onError: (err) => {
      setActionSuccess(null);
      setActionError(extractApiErrorMessage(err));
    },
  });

  if (isLoadingSession) {
    return (
      <Box display="flex" justifyContent="center" py={8}>
        <CircularProgress />
      </Box>
    );
  }

  if (!user || user.role !== 'ADMIN') {
    return <Navigate to="/admin/login" replace />;
  }

  function handleDepositSubmit(event: FormEvent) {
    event.preventDefault();
    if (!depositAccount) return;
    setActionError(null);
    depositMutation.mutate({
      accountId: depositAccount.accountId,
      amount: depositAmount.trim(),
      description: depositDescription.trim(),
    });
  }

  function handleStatusSubmit(event: FormEvent) {
    event.preventDefault();
    if (!statusTargetAccount) return;
    setActionError(null);
    const nextStatus = statusTargetAccount.status === 'ACTIVE' ? 'FROZEN' : 'ACTIVE';
    statusMutation.mutate({
      accountId: statusTargetAccount.accountId,
      nextStatus,
      reason: statusReason.trim(),
    });
  }

  return (
    <Box>
      <AppBar position="static" color="secondary" elevation={0}>
        <Toolbar>
          <Typography variant="h6" sx={{ flexGrow: 1 }}>
            BAP Bank · Cổng Quản Trị (Backoffice)
          </Typography>
          <Typography variant="body2" sx={{ mr: 2, display: { xs: 'none', sm: 'block' } }}>
            ADMIN: {user.email}
          </Typography>
          <Button color="inherit" component={RouterLink} to="/" sx={{ mr: 1 }}>
            Đổi Cổng
          </Button>
          <Button color="inherit" variant="outlined" size="small" onClick={logout}>
            Đăng xuất
          </Button>
        </Toolbar>
      </AppBar>

      <Container maxWidth="lg" sx={{ py: 4 }}>
        <Stack spacing={3}>
          <BackendStatusBadge />

          <Box sx={{ borderBottom: 1, borderColor: 'divider' }}>
            <Tabs
              value={activeTab}
              onChange={(_, next) => setActiveTab(next)}
              textColor="secondary"
              indicatorColor="secondary"
              variant="scrollable"
              scrollButtons="auto"
            >
              <Tab label="Quản lý Tài khoản & Nạp tiền" />
              <Tab label="Danh sách Khách hàng" />
              <Tab label="Lịch sử Giao dịch" />
              <Tab label="Sổ cái kép (Ledger)" />
              <Tab label="Nhật ký Kiểm toán (Audit)" />
            </Tabs>
          </Box>

          {actionSuccess && <Alert severity="success">{actionSuccess}</Alert>}
          {actionError && <Alert severity="error">{actionError}</Alert>}

          {/* Tab 0: Bảng tài khoản khách hàng + Nạp tiền mô phỏng + Khóa/Mở khóa */}
          {activeTab === 0 && (
            <Card variant="outlined">
              <CardContent sx={{ p: 3 }}>
                <Stack
                  direction={{ xs: 'column', md: 'row' }}
                  justifyContent="space-between"
                  alignItems={{ xs: 'stretch', md: 'center' }}
                  spacing={2}
                  mb={3}
                >
                  <Typography variant="h6">Quản lý Tài khoản khách hàng</Typography>
                  <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1}>
                    <TextField
                      select
                      size="small"
                      label="Trạng thái"
                      value={statusFilter}
                      onChange={(e) => {
                        setAccountPage(0);
                        setStatusFilter(e.target.value);
                      }}
                      sx={{ minWidth: 150 }}
                    >
                      <MenuItem value="">Tất cả</MenuItem>
                      <MenuItem value="ACTIVE">ACTIVE</MenuItem>
                      <MenuItem value="FROZEN">FROZEN</MenuItem>
                    </TextField>
                    <TextField
                      size="small"
                      placeholder="Số tài khoản (BAP...)"
                      value={accountNumberInput}
                      onChange={(e) => setAccountNumberInput(e.target.value)}
                    />
                    <Button
                      variant="contained"
                      color="secondary"
                      onClick={() => {
                        setAccountPage(0);
                        setAppliedAccountNumber(accountNumberInput);
                      }}
                    >
                      Lọc
                    </Button>
                  </Stack>
                </Stack>

                {accountsQuery.isLoading && <CircularProgress size={24} />}
                {accountsQuery.isError && (
                  <Alert severity="error">{extractApiErrorMessage(accountsQuery.error)}</Alert>
                )}

                {accountsQuery.data && (
                  <>
                    <Table size="small">
                      <TableHead>
                        <TableRow>
                          <TableCell>ID</TableCell>
                          <TableCell>Số tài khoản</TableCell>
                          <TableCell>Customer ID</TableCell>
                          <TableCell align="right">Số dư (VND)</TableCell>
                          <TableCell>Trạng thái</TableCell>
                          <TableCell>Ngày mở (giờ VN)</TableCell>
                          <TableCell align="right">Thao tác</TableCell>
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {accountsQuery.data.items.length === 0 ? (
                          <TableRow>
                            <TableCell colSpan={7} align="center">
                              Chưa có tài khoản ngân hàng nào. Hãy đăng nhập Cổng Khách Hàng để mở tài khoản trước!
                            </TableCell>
                          </TableRow>
                        ) : (
                          accountsQuery.data.items.map((acc) => (
                            <TableRow key={acc.accountId} hover>
                              <TableCell>#{acc.accountId}</TableCell>
                              <TableCell>
                                <strong>{acc.accountNumber}</strong>
                              </TableCell>
                              <TableCell>{acc.customerId}</TableCell>
                              <TableCell align="right">
                                <strong>{formatVnd(acc.balance)}</strong>
                              </TableCell>
                              <TableCell>
                                <Chip
                                  size="small"
                                  label={acc.status}
                                  color={acc.status === 'ACTIVE' ? 'success' : 'error'}
                                />
                              </TableCell>
                              <TableCell>{formatVietnamTime(acc.createdAt)}</TableCell>
                              <TableCell align="right">
                                <Stack direction="row" spacing={1} justifyContent="flex-end">
                                  <Button
                                    size="small"
                                    variant="contained"
                                    color="secondary"
                                    disabled={acc.status !== 'ACTIVE'}
                                    onClick={() => {
                                      setActionError(null);
                                      setDepositAccount(acc);
                                    }}
                                  >
                                    Nạp tiền
                                  </Button>
                                  <Button
                                    size="small"
                                    variant="outlined"
                                    color={acc.status === 'ACTIVE' ? 'error' : 'success'}
                                    onClick={() => {
                                      setActionError(null);
                                      setStatusReason('');
                                      setStatusTargetAccount(acc);
                                    }}
                                  >
                                    {acc.status === 'ACTIVE' ? 'Khóa' : 'Mở khóa'}
                                  </Button>
                                </Stack>
                              </TableCell>
                            </TableRow>
                          ))
                        )}
                      </TableBody>
                    </Table>

                    <TablePagination
                      component="div"
                      count={accountsQuery.data.totalElements}
                      page={accountsQuery.data.page}
                      rowsPerPage={accountsQuery.data.size}
                      rowsPerPageOptions={[5, 10, 20]}
                      onPageChange={(_, newPage) => setAccountPage(newPage)}
                      onRowsPerPageChange={(e) => {
                        setAccountRowsPerPage(parseInt(e.target.value, 10));
                        setAccountPage(0);
                      }}
                    />
                  </>
                )}
              </CardContent>
            </Card>
          )}

          {/* Tab 1: Bảng danh sách khách hàng */}
          {activeTab === 1 && (
            <Card variant="outlined">
              <CardContent sx={{ p: 3 }}>
                <Stack
                  direction={{ xs: 'column', sm: 'row' }}
                  justifyContent="space-between"
                  alignItems={{ xs: 'stretch', sm: 'center' }}
                  spacing={2}
                  mb={3}
                >
                  <Typography variant="h6">Danh sách Khách hàng</Typography>
                  <Stack direction="row" spacing={1}>
                    <TextField
                      size="small"
                      placeholder="Tìm theo họ tên..."
                      value={customerSearchInput}
                      onChange={(e) => setCustomerSearchInput(e.target.value)}
                    />
                    <Button
                      variant="contained"
                      color="secondary"
                      onClick={() => {
                        setCustomerPage(0);
                        setAppliedCustomerQuery(customerSearchInput);
                      }}
                    >
                      Tìm kiếm
                    </Button>
                  </Stack>
                </Stack>

                {customersQuery.isLoading && <CircularProgress size={24} />}
                {customersQuery.isError && (
                  <Alert severity="error">{extractApiErrorMessage(customersQuery.error)}</Alert>
                )}

                {customersQuery.data && (
                  <>
                    <Table size="small">
                      <TableHead>
                        <TableRow>
                          <TableCell>Customer ID</TableCell>
                          <TableCell>Họ và tên</TableCell>
                          <TableCell>Email</TableCell>
                          <TableCell>SĐT mô phỏng</TableCell>
                          <TableCell>Ngày tạo (giờ VN)</TableCell>
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {customersQuery.data.items.length === 0 ? (
                          <TableRow>
                            <TableCell colSpan={5} align="center">
                              Chưa có khách hàng nào khớp điều kiện tìm kiếm.
                            </TableCell>
                          </TableRow>
                        ) : (
                          customersQuery.data.items.map((c) => (
                            <TableRow key={c.customerId} hover>
                              <TableCell>{c.customerId}</TableCell>
                              <TableCell>{c.fullName}</TableCell>
                              <TableCell>{c.email}</TableCell>
                              <TableCell>{c.phoneNumber ?? '—'}</TableCell>
                              <TableCell>{formatVietnamTime(c.createdAt)}</TableCell>
                            </TableRow>
                          ))
                        )}
                      </TableBody>
                    </Table>

                    <TablePagination
                      component="div"
                      count={customersQuery.data.totalElements}
                      page={customersQuery.data.page}
                      rowsPerPage={customersQuery.data.size}
                      rowsPerPageOptions={[5, 10, 20]}
                      onPageChange={(_, newPage) => setCustomerPage(newPage)}
                      onRowsPerPageChange={(e) => {
                        setCustomerRowsPerPage(parseInt(e.target.value, 10));
                        setCustomerPage(0);
                      }}
                    />
                  </>
                )}
              </CardContent>
            </Card>
          )}

          {/* Tab 2: Lịch sử Giao dịch toàn hệ thống (Slice 4) */}
          {activeTab === 2 && (
            <Card variant="outlined">
              <CardContent sx={{ p: 3 }}>
                <Stack
                  direction={{ xs: 'column', md: 'row' }}
                  justifyContent="space-between"
                  alignItems={{ xs: 'stretch', md: 'center' }}
                  spacing={2}
                  mb={3}
                >
                  <Box>
                    <Typography variant="h6">Lịch sử Giao dịch toàn hệ thống</Typography>
                    <Typography variant="body2" color="text.secondary">
                      Theo dõi mọi lệnh Nạp tiền (DEPOSIT), Chuyển tiền (TRANSFER) và Hoàn tác (REVERSAL).
                    </Typography>
                  </Box>
                  <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1}>
                    <TextField
                      select
                      size="small"
                      label="Loại giao dịch"
                      value={txTypeFilter}
                      onChange={(e) => {
                        setTxPage(0);
                        setTxTypeFilter(e.target.value);
                      }}
                      sx={{ minWidth: 160 }}
                    >
                      <MenuItem value="">Tất cả loại</MenuItem>
                      <MenuItem value="DEPOSIT">DEPOSIT</MenuItem>
                      <MenuItem value="TRANSFER">TRANSFER</MenuItem>
                      <MenuItem value="REVERSAL">REVERSAL</MenuItem>
                    </TextField>
                    <TextField
                      size="small"
                      placeholder="Lọc theo Account ID..."
                      value={txAccountIdInput}
                      onChange={(e) => setTxAccountIdInput(e.target.value)}
                      sx={{ width: 170 }}
                    />
                    <Button
                      variant="contained"
                      color="secondary"
                      onClick={() => {
                        setTxPage(0);
                        setAppliedTxAccountId(txAccountIdInput);
                      }}
                    >
                      Lọc
                    </Button>
                  </Stack>
                </Stack>

                {transactionsQuery.isLoading && <CircularProgress size={24} />}
                {transactionsQuery.isError && (
                  <Alert severity="error">{extractApiErrorMessage(transactionsQuery.error)}</Alert>
                )}

                {transactionsQuery.data && (
                  <>
                    <TableContainer sx={{ overflowX: 'auto' }}>
                      <Table size="small">
                        <TableHead>
                          <TableRow>
                            <TableCell>ID</TableCell>
                            <TableCell>Mã tham chiếu</TableCell>
                            <TableCell>Loại</TableCell>
                            <TableCell>Nguồn → Đích</TableCell>
                            <TableCell align="right">Số tiền (VND)</TableCell>
                            <TableCell>Người khởi tạo</TableCell>
                            <TableCell>Nội dung</TableCell>
                            <TableCell>Thời gian (VN)</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {transactionsQuery.data.items.length === 0 ? (
                            <TableRow>
                              <TableCell colSpan={8} align="center">
                                Chưa có giao dịch nào khớp điều kiện lọc.
                              </TableCell>
                            </TableRow>
                          ) : (
                            transactionsQuery.data.items.map((tx) => (
                              <TableRow key={tx.transactionId} hover>
                                <TableCell>#{tx.transactionId}</TableCell>
                                <TableCell>
                                  <code>{tx.referenceCode}</code>
                                </TableCell>
                                <TableCell>
                                  <Chip
                                    size="small"
                                    label={tx.type}
                                    color={
                                      tx.type === 'DEPOSIT'
                                        ? 'success'
                                        : tx.type === 'REVERSAL'
                                          ? 'warning'
                                          : 'primary'
                                    }
                                  />
                                </TableCell>
                                <TableCell>
                                  {tx.sourceAccountId === null
                                    ? 'SIMULATED_CASH'
                                    : `TK #${tx.sourceAccountId}`}{' '}
                                  → TK #{tx.targetAccountId}
                                </TableCell>
                                <TableCell align="right">
                                  <strong>{formatVnd(tx.amount)}</strong>
                                </TableCell>
                                <TableCell>User #{tx.initiatedByUserId}</TableCell>
                                <TableCell>{tx.description || '—'}</TableCell>
                                <TableCell>{formatVietnamTime(tx.createdAt)}</TableCell>
                              </TableRow>
                            ))
                          )}
                        </TableBody>
                      </Table>
                    </TableContainer>

                    <TablePagination
                      component="div"
                      count={transactionsQuery.data.totalElements}
                      page={transactionsQuery.data.page}
                      rowsPerPage={transactionsQuery.data.size}
                      rowsPerPageOptions={[5, 10, 20, 50]}
                      onPageChange={(_, newPage) => setTxPage(newPage)}
                      onRowsPerPageChange={(e) => {
                        setTxRowsPerPage(parseInt(e.target.value, 10));
                        setTxPage(0);
                      }}
                    />
                  </>
                )}
              </CardContent>
            </Card>
          )}

          {/* Tab 3: Sổ cái kép (Ledger) & Đối soát thời gian thực (Slice 4) */}
          {activeTab === 3 && (
            <Stack spacing={3}>
              {/* Thẻ Đối soát Sổ cái kép (Reconciliation) */}
              <Card variant="outlined">
                <CardContent sx={{ p: 3 }}>
                  <Stack
                    direction={{ xs: 'column', sm: 'row' }}
                    justifyContent="space-between"
                    alignItems={{ xs: 'stretch', sm: 'center' }}
                    spacing={2}
                    mb={2}
                  >
                    <Box>
                      <Typography variant="h6">Đối soát Sổ cái kép (Reconciliation)</Typography>
                      <Typography variant="body2" color="text.secondary">
                        Kiểm tra phương trình kế toán: Tổng tiền phát hành (SIMULATED_CASH) phải khớp 100% Tổng số dư mọi tài khoản khách hàng và bảng Posting gốc.
                      </Typography>
                    </Box>
                    <Button
                      variant="outlined"
                      color="secondary"
                      startIcon={<RefreshOutlinedIcon />}
                      onClick={() => reconciliationQuery.refetch()}
                      disabled={reconciliationQuery.isFetching}
                    >
                      {reconciliationQuery.isFetching ? 'Đang đối soát...' : 'Chạy đối soát lại'}
                    </Button>
                  </Stack>

                  {reconciliationQuery.isLoading && <CircularProgress size={24} />}
                  {reconciliationQuery.isError && (
                    <Alert severity="error">
                      {extractApiErrorMessage(reconciliationQuery.error)}
                    </Alert>
                  )}

                  {reconciliationQuery.data && (
                    <Stack spacing={2}>
                      <Alert severity={reconciliationQuery.data.balanced ? 'success' : 'error'}>
                        {reconciliationQuery.data.balanced
                          ? 'SỔ CÁI CÂN BẰNG 100% — Không phát hiện bất kỳ sai lệch nào giữa Posting gốc và Balance Projection.'
                          : `PHÁT HIỆN SAI LỆCH SỔ CÁI (${reconciliationQuery.data.discrepancies.length} lỗi): ${reconciliationQuery.data.discrepancies.join(' · ')}`}
                      </Alert>
                      <Grid container spacing={2}>
                        <Grid size={{ xs: 12, md: 6 }}>
                          <Card variant="outlined">
                            <CardContent>
                              <Typography variant="caption" color="text.secondary">
                                Tài sản mô phỏng (SIMULATED_CASH — ASSET)
                              </Typography>
                              <Typography variant="h6" fontWeight={700} color="secondary.main">
                                {formatVnd(reconciliationQuery.data.simulatedCashBalance)}
                              </Typography>
                            </CardContent>
                          </Card>
                        </Grid>
                        <Grid size={{ xs: 12, md: 6 }}>
                          <Card variant="outlined">
                            <CardContent>
                              <Typography variant="caption" color="text.secondary">
                                Tổng tiền gửi khách hàng (CUSTOMER LIABILITY)
                              </Typography>
                              <Typography variant="h6" fontWeight={700} color="primary.main">
                                {formatVnd(reconciliationQuery.data.totalCustomerBalances)}
                              </Typography>
                            </CardContent>
                          </Card>
                        </Grid>
                      </Grid>
                    </Stack>
                  )}
                </CardContent>
              </Card>

              {/* Bảng danh sách Chứng từ sổ cái (Journal) */}
              <Card variant="outlined">
                <CardContent sx={{ p: 3 }}>
                  <Stack
                    direction={{ xs: 'column', sm: 'row' }}
                    justifyContent="space-between"
                    alignItems={{ xs: 'stretch', sm: 'center' }}
                    spacing={2}
                    mb={3}
                  >
                    <Typography variant="h6">Chứng từ Sổ cái kép (Journals)</Typography>
                    <TextField
                      select
                      size="small"
                      label="Loại chứng từ"
                      value={journalTypeFilter}
                      onChange={(e) => {
                        setJournalPage(0);
                        setJournalTypeFilter(e.target.value);
                      }}
                      sx={{ minWidth: 180 }}
                    >
                      <MenuItem value="">Tất cả</MenuItem>
                      <MenuItem value="DEPOSIT">DEPOSIT</MenuItem>
                      <MenuItem value="TRANSFER">TRANSFER</MenuItem>
                      <MenuItem value="REVERSAL">REVERSAL</MenuItem>
                    </TextField>
                  </Stack>

                  {journalsQuery.isLoading && <CircularProgress size={24} />}
                  {journalsQuery.isError && (
                    <Alert severity="error">{extractApiErrorMessage(journalsQuery.error)}</Alert>
                  )}

                  {journalsQuery.data && (
                    <>
                      <TableContainer sx={{ overflowX: 'auto' }}>
                        <Table size="small">
                          <TableHead>
                            <TableRow>
                              <TableCell>Journal ID</TableCell>
                              <TableCell>Business TX ID</TableCell>
                              <TableCell>Loại chứng từ</TableCell>
                              <TableCell>Đảo chứng từ</TableCell>
                              <TableCell>Diễn giải</TableCell>
                              <TableCell>Ghi sổ lúc (VN)</TableCell>
                              <TableCell align="right">Chi tiết Nợ/Có</TableCell>
                            </TableRow>
                          </TableHead>
                          <TableBody>
                            {journalsQuery.data.items.length === 0 ? (
                              <TableRow>
                                <TableCell colSpan={7} align="center">
                                  Chưa có chứng từ sổ cái nào được ghi nhận.
                                </TableCell>
                              </TableRow>
                            ) : (
                              journalsQuery.data.items.map((j) => (
                                <TableRow key={j.journalId} hover>
                                  <TableCell>
                                    <strong>#{j.journalId}</strong>
                                  </TableCell>
                                  <TableCell>TX #{j.businessTxId}</TableCell>
                                  <TableCell>
                                    <Chip
                                      size="small"
                                      label={j.journalType}
                                      color={
                                        j.journalType === 'DEPOSIT'
                                          ? 'success'
                                          : j.journalType === 'REVERSAL'
                                            ? 'warning'
                                            : 'primary'
                                      }
                                    />
                                  </TableCell>
                                  <TableCell>
                                    {j.reversalOfJournalId ? `Journal #${j.reversalOfJournalId}` : '—'}
                                  </TableCell>
                                  <TableCell>{j.description || '—'}</TableCell>
                                  <TableCell>{formatVietnamTime(j.postedAt)}</TableCell>
                                  <TableCell align="right">
                                    <Button
                                      size="small"
                                      variant="outlined"
                                      color="secondary"
                                      startIcon={<VisibilityOutlinedIcon />}
                                      onClick={() => setSelectedJournalId(j.journalId)}
                                    >
                                      Xem Postings
                                    </Button>
                                  </TableCell>
                                </TableRow>
                              ))
                            )}
                          </TableBody>
                        </Table>
                      </TableContainer>

                      <TablePagination
                        component="div"
                        count={journalsQuery.data.totalElements}
                        page={journalsQuery.data.page}
                        rowsPerPage={journalsQuery.data.size}
                        rowsPerPageOptions={[5, 10, 20]}
                        onPageChange={(_, newPage) => setJournalPage(newPage)}
                        onRowsPerPageChange={(e) => {
                          setJournalRowsPerPage(parseInt(e.target.value, 10));
                          setJournalPage(0);
                        }}
                      />
                    </>
                  )}
                </CardContent>
              </Card>
            </Stack>
          )}

          {/* Tab 4: Nhật ký Kiểm toán (Audit Log) toàn hệ thống (Slice 4) */}
          {activeTab === 4 && (
            <Card variant="outlined">
              <CardContent sx={{ p: 3 }}>
                <Stack
                  direction={{ xs: 'column', md: 'row' }}
                  justifyContent="space-between"
                  alignItems={{ xs: 'stretch', md: 'center' }}
                  spacing={2}
                  mb={3}
                >
                  <Box>
                    <Typography variant="h6">Nhật ký Kiểm toán (Audit Log — Bất biến)</Typography>
                    <Typography variant="body2" color="text.secondary">
                      Camera an ninh ghi nhận mọi giao dịch tiền thành công, thao tác Admin và sự kiện bảo mật (LOGIN_FAILED, ACCESS_DENIED_403).
                    </Typography>
                  </Box>
                  <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1}>
                    <TextField
                      select
                      size="small"
                      label="Kết quả"
                      value={auditOutcomeFilter}
                      onChange={(e) => {
                        setAuditPage(0);
                        setAuditOutcomeFilter(e.target.value);
                      }}
                      sx={{ minWidth: 140 }}
                    >
                      <MenuItem value="">Tất cả</MenuItem>
                      <MenuItem value="SUCCESS">SUCCESS</MenuItem>
                      <MenuItem value="FAILURE">FAILURE</MenuItem>
                    </TextField>
                    <TextField
                      size="small"
                      placeholder="Mã hành động (vd: DEPOSIT_COMPLETED)"
                      value={auditActionInput}
                      onChange={(e) => setAuditActionInput(e.target.value)}
                      sx={{ minWidth: 230 }}
                    />
                    <Button
                      variant="contained"
                      color="secondary"
                      onClick={() => {
                        setAuditPage(0);
                        setAppliedAuditAction(auditActionInput);
                      }}
                    >
                      Lọc
                    </Button>
                  </Stack>
                </Stack>

                {auditLogsQuery.isLoading && <CircularProgress size={24} />}
                {auditLogsQuery.isError && (
                  <Alert severity="error">{extractApiErrorMessage(auditLogsQuery.error)}</Alert>
                )}

                {auditLogsQuery.data && (
                  <>
                    <TableContainer sx={{ overflowX: 'auto' }}>
                      <Table size="small">
                        <TableHead>
                          <TableRow>
                            <TableCell>ID</TableCell>
                            <TableCell>Thời gian (VN)</TableCell>
                            <TableCell>Hành động</TableCell>
                            <TableCell>Kết quả</TableCell>
                            <TableCell>Tác nhân</TableCell>
                            <TableCell>Đối tượng</TableCell>
                            <TableCell>Chi tiết Metadata</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {auditLogsQuery.data.items.length === 0 ? (
                            <TableRow>
                              <TableCell colSpan={7} align="center">
                                Chưa có bản ghi kiểm toán nào khớp bộ lọc.
                              </TableCell>
                            </TableRow>
                          ) : (
                            auditLogsQuery.data.items.map((log) => (
                              <TableRow key={log.auditId} hover>
                                <TableCell>#{log.auditId}</TableCell>
                                <TableCell sx={{ whiteSpace: 'nowrap' }}>
                                  {formatVietnamTime(log.occurredAt)}
                                </TableCell>
                                <TableCell>
                                  <code>{log.action}</code>
                                </TableCell>
                                <TableCell>
                                  <Chip
                                    size="small"
                                    label={log.outcome}
                                    color={log.outcome === 'SUCCESS' ? 'success' : 'error'}
                                  />
                                </TableCell>
                                <TableCell>
                                  {log.actorRole}
                                  {log.actorUserId !== null ? ` (#${log.actorUserId})` : ''}
                                </TableCell>
                                <TableCell>
                                  {log.targetType}: <code>{log.targetId}</code>
                                </TableCell>
                                <TableCell>
                                  <Typography
                                    variant="caption"
                                    component="code"
                                    sx={{ wordBreak: 'break-all' }}
                                  >
                                    {log.metadata ? JSON.stringify(log.metadata) : '—'}
                                  </Typography>
                                </TableCell>
                              </TableRow>
                            ))
                          )}
                        </TableBody>
                      </Table>
                    </TableContainer>

                    <TablePagination
                      component="div"
                      count={auditLogsQuery.data.totalElements}
                      page={auditLogsQuery.data.page}
                      rowsPerPage={auditLogsQuery.data.size}
                      rowsPerPageOptions={[10, 15, 30, 50]}
                      onPageChange={(_, newPage) => setAuditPage(newPage)}
                      onRowsPerPageChange={(e) => {
                        setAuditRowsPerPage(parseInt(e.target.value, 10));
                        setAuditPage(0);
                      }}
                    />
                  </>
                )}
              </CardContent>
            </Card>
          )}
        </Stack>
      </Container>

      {/* Dialog xem chi tiết các dòng hạch toán Nợ/Có (Postings) của 1 chứng từ Journal */}
      <Dialog
        open={selectedJournalId !== null}
        onClose={() => setSelectedJournalId(null)}
        fullWidth
        maxWidth="md"
      >
        <DialogTitle>
          Chi tiết Chứng từ Sổ cái {selectedJournalId ? `#${selectedJournalId}` : ''}
        </DialogTitle>
        <DialogContent>
          {journalDetailQuery.isLoading && (
            <Box display="flex" justifyContent="center" py={4}>
              <CircularProgress size={28} />
            </Box>
          )}
          {journalDetailQuery.isError && (
            <Alert severity="error">{extractApiErrorMessage(journalDetailQuery.error)}</Alert>
          )}
          {journalDetailQuery.data && (
            <Stack spacing={2} mt={1}>
              <Typography variant="body2" color="text.secondary">
                Loại: <strong>{journalDetailQuery.data.journalType}</strong> · Business TX:{' '}
                <strong>#{journalDetailQuery.data.businessTxId}</strong> · Ghi sổ lúc (VN):{' '}
                <strong>{formatVietnamTime(journalDetailQuery.data.postedAt)}</strong>
              </Typography>
              {journalDetailQuery.data.description && (
                <Typography variant="body2">
                  Diễn giải: {journalDetailQuery.data.description}
                </Typography>
              )}

              <TableContainer sx={{ overflowX: 'auto' }}>
                <Table size="small">
                  <TableHead>
                    <TableRow>
                      <TableCell>Dòng</TableCell>
                      <TableCell>Mã TK Sổ cái</TableCell>
                      <TableCell>Nhóm kế toán</TableCell>
                      <TableCell>Bên (Side)</TableCell>
                      <TableCell align="right">Số tiền (VND)</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {journalDetailQuery.data.postings.map((p) => (
                      <TableRow key={p.postingId}>
                        <TableCell>#{p.lineNo}</TableCell>
                        <TableCell>
                          <code>{p.ledgerAccountCode}</code>
                        </TableCell>
                        <TableCell>{p.accountType}</TableCell>
                        <TableCell>
                          <Chip
                            size="small"
                            label={p.side}
                            color={p.side === 'CREDIT' ? 'success' : 'warning'}
                          />
                        </TableCell>
                        <TableCell align="right">
                          <strong>{formatVnd(p.amount)}</strong>
                        </TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </TableContainer>
            </Stack>
          )}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setSelectedJournalId(null)} variant="contained" color="secondary">
            Đóng
          </Button>
        </DialogActions>
      </Dialog>

      {/* Dialog Nạp tiền mô phỏng qua sổ cái kép */}
      <Dialog
        open={Boolean(depositAccount)}
        onClose={() => !depositMutation.isPending && setDepositAccount(null)}
        fullWidth
        maxWidth="xs"
      >
        <Box component="form" onSubmit={handleDepositSubmit}>
          <DialogTitle>Nạp tiền mô phỏng (Ledger)</DialogTitle>
          <DialogContent>
            <Stack spacing={2.5} mt={1}>
              <Typography variant="body2" color="text.secondary">
                Tài khoản đích: <strong>{depositAccount?.accountNumber}</strong> (#{depositAccount?.accountId})
                <br />
                Hạch toán sổ cái kép: <em>Nợ SIMULATED_CASH / Có Tài khoản khách</em>.
              </Typography>
              <TextField
                label="Số tiền VND (1.000 – 50.000.000)"
                value={depositAmount}
                onChange={(e) => setDepositAmount(e.target.value)}
                required
                fullWidth
                helperText="Nhập số nguyên dương, ví dụ: 150000"
              />
              <TextField
                label="Nội dung nạp tiền"
                value={depositDescription}
                onChange={(e) => setDepositDescription(e.target.value)}
                fullWidth
                inputProps={{ maxLength: 255 }}
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button onClick={() => setDepositAccount(null)} disabled={depositMutation.isPending}>
              Hủy
            </Button>
            <Button
              type="submit"
              variant="contained"
              color="secondary"
              disabled={depositMutation.isPending}
            >
              {depositMutation.isPending ? 'Đang hạch toán...' : 'Xác nhận nạp tiền'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>

      {/* Dialog Khóa / Mở khóa tài khoản */}
      <Dialog
        open={Boolean(statusTargetAccount)}
        onClose={() => !statusMutation.isPending && setStatusTargetAccount(null)}
        fullWidth
        maxWidth="xs"
      >
        <Box component="form" onSubmit={handleStatusSubmit}>
          <DialogTitle>
            {statusTargetAccount?.status === 'ACTIVE'
              ? 'Khóa tài khoản (FROZEN)'
              : 'Mở khóa tài khoản (ACTIVE)'}
          </DialogTitle>
          <DialogContent>
            <Stack spacing={2} mt={1}>
              <Typography variant="body2" color="text.secondary">
                Tài khoản: <strong>{statusTargetAccount?.accountNumber}</strong>.
                Thao tác này khóa hàng DB (<code>FOR UPDATE</code>) và ghi Audit Log đồng bộ.
              </Typography>
              <TextField
                label="Lý do (bắt buộc cho Audit Log)"
                value={statusReason}
                onChange={(e) => setStatusReason(e.target.value)}
                required
                fullWidth
                placeholder="Ví dụ: Kiểm tra xác minh giao dịch mô phỏng"
              />
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button
              onClick={() => setStatusTargetAccount(null)}
              disabled={statusMutation.isPending}
            >
              Hủy
            </Button>
            <Button
              type="submit"
              variant="contained"
              color={statusTargetAccount?.status === 'ACTIVE' ? 'error' : 'success'}
              disabled={statusMutation.isPending}
            >
              {statusMutation.isPending ? 'Đang cập nhật...' : 'Xác nhận'}
            </Button>
          </DialogActions>
        </Box>
      </Dialog>
    </Box>
  );
}
