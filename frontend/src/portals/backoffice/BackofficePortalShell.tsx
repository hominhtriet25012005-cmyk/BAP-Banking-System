// Khung giao diện Cổng Quản Trị sau khi đăng nhập (Slice 1 + Slice 2).
// Gồm 2 tab: (1) Quản lý Tài khoản + Nạp tiền mô phỏng + Khóa/Mở khóa và (2) Danh sách Khách hàng.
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
  MenuItem,
  Stack,
  Tab,
  Tabs,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TablePagination,
  TableRow,
  TextField,
  Toolbar,
  Typography,
} from '@mui/material';
import {
  adminDepositApi,
  extractApiErrorMessage,
  fetchAdminAccountsApi,
  fetchAdminCustomersApi,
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

  // Tab 0: Quản lý Tài khoản & Nạp tiền mô phỏng, Tab 1: Danh sách Khách hàng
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
    enabled: user?.role === 'ADMIN',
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
      queryClient.invalidateQueries({ queryKey: ['admin-accounts'] });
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
            >
              <Tab label="Quản lý Tài khoản & Nạp tiền mô phỏng" />
              <Tab label="Danh sách Khách hàng" />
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
        </Stack>
      </Container>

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
