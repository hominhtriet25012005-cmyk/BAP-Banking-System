// Khung giao diện Cổng Khách Hàng sau khi đăng nhập (Release 1 đầy đủ: Slice 1 → Slice 4).
// Gồm 4 tab: (1) Tài khoản & Số dư VND, (2) Chuyển tiền nội bộ VND, (3) Lịch sử giao dịch và (4) Hồ sơ cá nhân.
import { useEffect, useMemo, useState, type FormEvent } from 'react';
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
import AccountBalanceWalletOutlinedIcon from '@mui/icons-material/AccountBalanceWalletOutlined';
import AddCircleOutlineIcon from '@mui/icons-material/AddCircleOutline';
import SendOutlinedIcon from '@mui/icons-material/SendOutlined';
import {
  extractApiErrorMessage,
  fetchMyAccountsApi,
  fetchMyProfileApi,
  fetchTransactionsApi,
  formatVietnamTime,
  formatVnd,
  generateIdempotencyKey,
  openAccountApi,
  transferApi,
  updateMyProfileApi,
  type TransferResponse,
} from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { BackendStatusBadge } from '../../components/BackendStatusBadge';

export function CustomerPortalShell() {
  const { user, isLoadingSession, logout } = useAuth();
  const queryClient = useQueryClient();

  // Tab 0: Tài khoản & Số dư, Tab 1: Chuyển tiền nội bộ, Tab 2: Lịch sử giao dịch, Tab 3: Hồ sơ cá nhân
  const [activeTab, setActiveTab] = useState(0);

  // Bộ lọc & phân trang cho Tab Lịch sử giao dịch (Slice 4)
  const [historyAccountFilter, setHistoryAccountFilter] = useState<string>('');
  const [historyTypeFilter, setHistoryTypeFilter] = useState<string>('');
  const [historyPage, setHistoryPage] = useState(0);
  const [historyRowsPerPage, setHistoryRowsPerPage] = useState(10);

  // Trạng thái form hồ sơ cá nhân
  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [saveMessage, setSaveMessage] = useState<string | null>(null);
  const [saveError, setSaveError] = useState<string | null>(null);

  // Thông báo khi mở tài khoản ngân hàng mới
  const [accountMessage, setAccountMessage] = useState<string | null>(null);
  const [accountError, setAccountError] = useState<string | null>(null);

  // Trạng thái form Chuyển tiền nội bộ VND (Slice 3)
  const [sourceAccountId, setSourceAccountId] = useState<string>('');
  const [targetAccountNumber, setTargetAccountNumber] = useState('');
  const [transferAmount, setTransferAmount] = useState('');
  const [transferDescription, setTransferDescription] = useState('');
  const [transferReceipt, setTransferReceipt] = useState<{
    receipt: TransferResponse;
    idempotencyKey: string;
  } | null>(null);
  const [transferError, setTransferError] = useState<string | null>(null);

  const accountsQuery = useQuery({
    queryKey: ['customer-accounts', user?.userId],
    queryFn: fetchMyAccountsApi,
    enabled: user?.role === 'CUSTOMER',
  });

  const profileQuery = useQuery({
    queryKey: ['customer-profile', user?.userId],
    queryFn: fetchMyProfileApi,
    enabled: user?.role === 'CUSTOMER',
  });

  // Chỉ tải lịch sử giao dịch khi khách hàng mở Tab 2 để tiết kiệm truy vấn không cần thiết.
  const transactionsQuery = useQuery({
    queryKey: [
      'customer-transactions',
      user?.userId,
      historyAccountFilter,
      historyTypeFilter,
      historyPage,
      historyRowsPerPage,
    ],
    queryFn: () =>
      fetchTransactionsApi({
        accountId: historyAccountFilter ? Number(historyAccountFilter) : undefined,
        type: historyTypeFilter || undefined,
        page: historyPage,
        size: historyRowsPerPage,
      }),
    enabled: user?.role === 'CUSTOMER' && activeTab === 2,
  });

  // Bản đồ nhanh accountId -> accountNumber giúp hiển thị số tài khoản thân thiện trong bảng Lịch sử giao dịch.
  const myAccountNumberMap = useMemo(() => {
    const map = new Map<number, string>();
    for (const acc of accountsQuery.data ?? []) {
      map.set(acc.accountId, acc.accountNumber);
    }
    return map;
  }, [accountsQuery.data]);

  // Tự động chọn sẵn tài khoản ACTIVE đầu tiên làm tài khoản nguồn khi mới tải danh sách.
  useEffect(() => {
    if (accountsQuery.data && accountsQuery.data.length > 0 && !sourceAccountId) {
      const firstActive = accountsQuery.data.find((a) => a.status === 'ACTIVE') ?? accountsQuery.data[0];
      setSourceAccountId(String(firstActive.accountId));
    }
  }, [accountsQuery.data, sourceAccountId]);

  useEffect(() => {
    if (profileQuery.data) {
      setFullName(profileQuery.data.fullName);
      setPhoneNumber(profileQuery.data.phoneNumber ?? '');
    }
  }, [profileQuery.data]);

  // Gọi API POST /api/v1/accounts để mở tài khoản thanh toán VND mới (số dư ban đầu = 0).
  const openAccountMutation = useMutation({
    mutationFn: openAccountApi,
    onSuccess: (created) => {
      setAccountError(null);
      setAccountMessage(
        `Đã mở thành công tài khoản ${created.accountNumber} (số dư ban đầu: ${formatVnd(created.balance)}).`
      );
      queryClient.invalidateQueries({ queryKey: ['customer-accounts', user?.userId] });
    },
    onError: (err) => {
      setAccountMessage(null);
      setAccountError(extractApiErrorMessage(err));
    },
  });

  // Chuyển tiền nội bộ: mỗi lần bấm Xác nhận tự sinh 1 Idempotency-Key (UUIDv4) mới theo ADR-003.
  const transferMutation = useMutation({
    mutationFn: async (input: {
      sourceId: number;
      targetAccNum: string;
      amount: string;
      description: string;
    }) => {
      const idempotencyKey = generateIdempotencyKey();
      const receipt = await transferApi(
        {
          sourceAccountId: input.sourceId,
          targetAccountNumber: input.targetAccNum,
          amount: input.amount,
          description: input.description || undefined,
        },
        idempotencyKey
      );
      return { receipt, idempotencyKey };
    },
    onSuccess: (result) => {
      setTransferError(null);
      setTransferReceipt(result);
      setTransferAmount('');
      setTransferDescription('');
      // Làm mới ngay danh sách tài khoản và lịch sử giao dịch để số dư nguồn cập nhật tức thì.
      queryClient.invalidateQueries({ queryKey: ['customer-accounts', user?.userId] });
      queryClient.invalidateQueries({ queryKey: ['customer-transactions', user?.userId] });
    },
    onError: (err) => {
      setTransferReceipt(null);
      setTransferError(extractApiErrorMessage(err));
    },
  });

  const updateProfileMutation = useMutation({
    mutationFn: updateMyProfileApi,
    onSuccess: (updated) => {
      queryClient.setQueryData(['customer-profile', user?.userId], updated);
      setSaveError(null);
      setSaveMessage('Đã cập nhật hồ sơ khách hàng thành công!');
    },
    onError: (err) => {
      setSaveMessage(null);
      setSaveError(extractApiErrorMessage(err));
    },
  });

  if (isLoadingSession) {
    return (
      <Box display="flex" justifyContent="center" py={8}>
        <CircularProgress />
      </Box>
    );
  }

  if (!user || user.role !== 'CUSTOMER') {
    return <Navigate to="/customer/login" replace />;
  }

  function handleTransferSubmit(event: FormEvent) {
    event.preventDefault();
    setTransferError(null);
    setTransferReceipt(null);
    if (!sourceAccountId) {
      setTransferError('Vui lòng chọn tài khoản nguồn.');
      return;
    }
    transferMutation.mutate({
      sourceId: Number(sourceAccountId),
      targetAccNum: targetAccountNumber.trim().toUpperCase(),
      amount: transferAmount.trim(),
      description: transferDescription.trim(),
    });
  }

  function handleSaveProfile(event: FormEvent) {
    event.preventDefault();
    setSaveMessage(null);
    setSaveError(null);
    updateProfileMutation.mutate({
      fullName: fullName.trim(),
      phoneNumber: phoneNumber.trim() || undefined,
    });
  }

  return (
    <Box>
      <AppBar position="static" color="primary" elevation={0}>
        <Toolbar>
          <Typography variant="h6" sx={{ flexGrow: 1 }}>
            BAP Bank · Cổng Khách Hàng
          </Typography>
          <Typography variant="body2" sx={{ mr: 2, display: { xs: 'none', sm: 'block' } }}>
            {user.email}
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
              variant="scrollable"
              scrollButtons="auto"
            >
              <Tab label="Tài khoản & Số dư" />
              <Tab label="Chuyển tiền nội bộ" />
              <Tab label="Lịch sử giao dịch" />
              <Tab label="Hồ sơ cá nhân" />
            </Tabs>
          </Box>

          {/* Tab 0: Danh sách tài khoản thanh toán VND & nút mở tài khoản mới */}
          {activeTab === 0 && (
            <Stack spacing={3}>
              <Stack
                direction={{ xs: 'column', sm: 'row' }}
                justifyContent="space-between"
                alignItems={{ xs: 'stretch', sm: 'center' }}
                spacing={2}
              >
                <Box>
                  <Typography variant="h6">Tài khoản thanh toán VND của bạn</Typography>
                  <Typography variant="body2" color="text.secondary">
                    Số dư được đọc trực tiếp từ Balance Projection của Sổ cái kép (Ledger).
                    Để nạp tiền mô phỏng, đăng nhập Cổng Quản Trị (ADMIN).
                  </Typography>
                </Box>
                <Button
                  variant="contained"
                  startIcon={<AddCircleOutlineIcon />}
                  onClick={() => openAccountMutation.mutate()}
                  disabled={openAccountMutation.isPending}
                >
                  {openAccountMutation.isPending ? 'Đang mở tài khoản...' : 'Mở tài khoản VND mới'}
                </Button>
              </Stack>

              {accountMessage && <Alert severity="success">{accountMessage}</Alert>}
              {accountError && <Alert severity="error">{accountError}</Alert>}
              {accountsQuery.isLoading && <CircularProgress size={24} />}
              {accountsQuery.isError && (
                <Alert severity="error">{extractApiErrorMessage(accountsQuery.error)}</Alert>
              )}

              {accountsQuery.data && accountsQuery.data.length === 0 && (
                <Card variant="outlined">
                  <CardContent>
                    <Typography variant="body1" color="text.secondary">
                      Bạn chưa có tài khoản ngân hàng nào. Bấm nút <strong>"Mở tài khoản VND mới"</strong> để khởi tạo ngay!
                    </Typography>
                  </CardContent>
                </Card>
              )}

              {accountsQuery.data && accountsQuery.data.length > 0 && (
                <Grid container spacing={2.5}>
                  {accountsQuery.data.map((acc) => (
                    <Grid key={acc.accountId} size={{ xs: 12, md: 6 }}>
                      <Card variant="outlined" sx={{ height: '100%' }}>
                        <CardContent>
                          <Stack direction="row" justifyContent="space-between" alignItems="center" mb={1.5}>
                            <Stack direction="row" spacing={1} alignItems="center">
                              <AccountBalanceWalletOutlinedIcon color="primary" />
                              <Typography variant="subtitle1" fontWeight={700}>
                                {acc.accountNumber}
                              </Typography>
                            </Stack>
                            <Chip
                              size="small"
                              label={acc.status === 'ACTIVE' ? 'Đang hoạt động' : 'Đang bị khóa'}
                              color={acc.status === 'ACTIVE' ? 'success' : 'error'}
                            />
                          </Stack>

                          <Typography variant="h5" color="primary.main" fontWeight={700} my={1.5}>
                            {formatVnd(acc.balance)}
                          </Typography>

                          <Typography variant="caption" color="text.secondary" display="block">
                            Mã tài khoản: #{acc.accountId} · Tiền tệ: {acc.currency}
                          </Typography>
                          <Typography variant="caption" color="text.secondary" display="block">
                            Mở lúc (giờ VN): {formatVietnamTime(acc.createdAt)}
                          </Typography>
                        </CardContent>
                      </Card>
                    </Grid>
                  ))}
                </Grid>
              )}
            </Stack>
          )}

          {/* Tab 1: Chuyển tiền nội bộ VND (Slice 3) */}
          {activeTab === 1 && (
            <Card variant="outlined">
              <CardContent sx={{ p: 3 }}>
                <Typography variant="h6" gutterBottom>
                  Chuyển tiền nội bộ BAP Bank (VND)
                </Typography>
                <Typography variant="body2" color="text.secondary" mb={3}>
                  Hạn mức Release 1: từ <strong>1.000 VND</strong> đến <strong>50.000.000 VND</strong>/lần.
                  Mỗi lần bấm Xác nhận hệ thống tự sinh <code>Idempotency-Key</code> mới và khóa bi quan theo thứ tự ID tăng dần chống Deadlock.
                </Typography>

                {accountsQuery.data && accountsQuery.data.length === 0 ? (
                  <Alert severity="info">
                    Bạn cần mở ít nhất 1 tài khoản VND ở tab <strong>Tài khoản &amp; Số dư</strong> trước khi chuyển tiền.
                  </Alert>
                ) : (
                  <Box component="form" onSubmit={handleTransferSubmit} maxWidth={560}>
                    <Stack spacing={2.5}>
                      {transferError && <Alert severity="error">{transferError}</Alert>}
                      {transferReceipt && (
                        <Alert severity="success">
                          <strong>Chuyển tiền thành công!</strong>
                          <br />
                          Đã chuyển <strong>{formatVnd(transferReceipt.receipt.amount)}</strong> tới số tài khoản{' '}
                          <strong>{transferReceipt.receipt.targetAccountNumber}</strong>.
                          <br />
                          Số dư còn lại: <strong>{formatVnd(transferReceipt.receipt.sourceBalanceAfter)}</strong>
                          <br />
                          Mã tham chiếu: <code>{transferReceipt.receipt.referenceCode}</code> · Thời gian (VN):{' '}
                          {formatVietnamTime(transferReceipt.receipt.createdAt)}
                        </Alert>
                      )}

                      <TextField
                        select
                        label="Tài khoản nguồn"
                        value={sourceAccountId}
                        onChange={(e) => setSourceAccountId(e.target.value)}
                        required
                        fullWidth
                      >
                        {(accountsQuery.data ?? []).map((acc) => (
                          <MenuItem key={acc.accountId} value={String(acc.accountId)}>
                            {acc.accountNumber} — Số dư: {formatVnd(acc.balance)} ({acc.status})
                          </MenuItem>
                        ))}
                      </TextField>

                      <TextField
                        label="Số tài khoản người nhận (BAP...)"
                        value={targetAccountNumber}
                        onChange={(e) => setTargetAccountNumber(e.target.value)}
                        required
                        fullWidth
                        placeholder="Ví dụ: BAP0123456789"
                      />

                      <TextField
                        label="Số tiền chuyển (VND)"
                        value={transferAmount}
                        onChange={(e) => setTransferAmount(e.target.value)}
                        required
                        fullWidth
                        placeholder="Ví dụ: 50000"
                        helperText="Nhập số nguyên dương VND (1.000 – 50.000.000), không nhập dấu chấm/phẩy."
                      />

                      <TextField
                        label="Nội dung chuyển tiền"
                        value={transferDescription}
                        onChange={(e) => setTransferDescription(e.target.value)}
                        fullWidth
                        inputProps={{ maxLength: 255 }}
                        placeholder="Ví dụ: Chuyen tien mo phong cho Binh"
                      />

                      <Box>
                        <Button
                          type="submit"
                          variant="contained"
                          size="large"
                          startIcon={<SendOutlinedIcon />}
                          disabled={transferMutation.isPending}
                        >
                          {transferMutation.isPending ? 'Đang xử lý chuyển tiền...' : 'Xác nhận chuyển tiền'}
                        </Button>
                      </Box>
                    </Stack>
                  </Box>
                )}
              </CardContent>
            </Card>
          )}

          {/* Tab 2: Lịch sử giao dịch cá nhân (Slice 4) */}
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
                    <Typography variant="h6">Lịch sử giao dịch của bạn</Typography>
                    <Typography variant="body2" color="text.secondary">
                      Hiển thị mọi giao dịch Nạp tiền, Chuyển tiền (đi/đến) và Hoàn tác liên quan đến tài khoản bạn sở hữu.
                    </Typography>
                  </Box>
                  <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
                    <TextField
                      select
                      size="small"
                      label="Lọc theo tài khoản"
                      value={historyAccountFilter}
                      onChange={(e) => {
                        setHistoryPage(0);
                        setHistoryAccountFilter(e.target.value);
                      }}
                      sx={{ minWidth: 200 }}
                    >
                      <MenuItem value="">Tất cả tài khoản của tôi</MenuItem>
                      {(accountsQuery.data ?? []).map((acc) => (
                        <MenuItem key={acc.accountId} value={String(acc.accountId)}>
                          {acc.accountNumber}
                        </MenuItem>
                      ))}
                    </TextField>
                    <TextField
                      select
                      size="small"
                      label="Loại giao dịch"
                      value={historyTypeFilter}
                      onChange={(e) => {
                        setHistoryPage(0);
                        setHistoryTypeFilter(e.target.value);
                      }}
                      sx={{ minWidth: 160 }}
                    >
                      <MenuItem value="">Tất cả loại</MenuItem>
                      <MenuItem value="DEPOSIT">Nạp tiền (DEPOSIT)</MenuItem>
                      <MenuItem value="TRANSFER">Chuyển tiền (TRANSFER)</MenuItem>
                      <MenuItem value="REVERSAL">Hoàn tác (REVERSAL)</MenuItem>
                    </TextField>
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
                            <TableCell>Mã tham chiếu</TableCell>
                            <TableCell>Loại / Chiều</TableCell>
                            <TableCell>TK Nguồn → Đích</TableCell>
                            <TableCell align="right">Số tiền (VND)</TableCell>
                            <TableCell>Nội dung</TableCell>
                            <TableCell>Thời gian (giờ VN)</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {transactionsQuery.data.items.length === 0 ? (
                            <TableRow>
                              <TableCell colSpan={6} align="center">
                                Chưa có giao dịch nào khớp bộ lọc.
                              </TableCell>
                            </TableRow>
                          ) : (
                            transactionsQuery.data.items.map((tx) => {
                              // Xác định giao dịch tiền ra hay tiền vào đối với góc nhìn của khách hàng hiện tại.
                              const isOwnSource =
                                tx.sourceAccountId !== null &&
                                myAccountNumberMap.has(tx.sourceAccountId);
                              const isOwnTarget = myAccountNumberMap.has(tx.targetAccountId);
                              const isOutgoing = isOwnSource && !isOwnTarget;
                              const isSelfTransfer = isOwnSource && isOwnTarget;

                              const sourceLabel =
                                tx.sourceAccountId === null
                                  ? 'SIMULATED_CASH'
                                  : myAccountNumberMap.get(tx.sourceAccountId) ??
                                    `TK #${tx.sourceAccountId}`;
                              const targetLabel =
                                myAccountNumberMap.get(tx.targetAccountId) ??
                                `TK #${tx.targetAccountId}`;

                              return (
                                <TableRow key={tx.transactionId} hover>
                                  <TableCell>
                                    <code>{tx.referenceCode}</code>
                                  </TableCell>
                                  <TableCell>
                                    <Stack direction="row" spacing={0.5} alignItems="center">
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
                                        variant="outlined"
                                      />
                                      <Chip
                                        size="small"
                                        label={
                                          isSelfTransfer
                                            ? 'Nội bộ'
                                            : isOutgoing
                                              ? 'Tiền ra'
                                              : 'Tiền vào'
                                        }
                                        color={
                                          isSelfTransfer
                                            ? 'default'
                                            : isOutgoing
                                              ? 'error'
                                              : 'success'
                                        }
                                      />
                                    </Stack>
                                  </TableCell>
                                  <TableCell>
                                    <Typography variant="caption" component="span">
                                      {sourceLabel} → {targetLabel}
                                    </Typography>
                                  </TableCell>
                                  <TableCell align="right">
                                    <Typography
                                      variant="body2"
                                      fontWeight={700}
                                      color={
                                        isSelfTransfer
                                          ? 'text.primary'
                                          : isOutgoing
                                            ? 'error.main'
                                            : 'success.main'
                                      }
                                    >
                                      {isSelfTransfer ? '' : isOutgoing ? '-' : '+'}
                                      {formatVnd(tx.amount)}
                                    </Typography>
                                  </TableCell>
                                  <TableCell>{tx.description || '—'}</TableCell>
                                  <TableCell>{formatVietnamTime(tx.createdAt)}</TableCell>
                                </TableRow>
                              );
                            })
                          )}
                        </TableBody>
                      </Table>
                    </TableContainer>

                    <TablePagination
                      component="div"
                      count={transactionsQuery.data.totalElements}
                      page={transactionsQuery.data.page}
                      rowsPerPage={transactionsQuery.data.size}
                      rowsPerPageOptions={[5, 10, 20]}
                      onPageChange={(_, newPage) => setHistoryPage(newPage)}
                      onRowsPerPageChange={(e) => {
                        setHistoryRowsPerPage(parseInt(e.target.value, 10));
                        setHistoryPage(0);
                      }}
                    />
                  </>
                )}
              </CardContent>
            </Card>
          )}

          {/* Tab 3: Xem và cập nhật hồ sơ khách hàng */}
          {activeTab === 3 && (
            <Card variant="outlined">
              <CardContent sx={{ p: 3 }}>
                <Typography variant="h6" gutterBottom>
                  Hồ sơ Khách hàng
                </Typography>

                {profileQuery.isLoading && <CircularProgress size={24} />}
                {profileQuery.isError && (
                  <Alert severity="error">{extractApiErrorMessage(profileQuery.error)}</Alert>
                )}

                {profileQuery.data && (
                  <Box component="form" onSubmit={handleSaveProfile} mt={2}>
                    <Stack spacing={2.5}>
                      {saveMessage && <Alert severity="success">{saveMessage}</Alert>}
                      {saveError && <Alert severity="error">{saveError}</Alert>}

                      <TextField
                        label="Mã khách hàng (Customer ID)"
                        value={profileQuery.data.customerId}
                        disabled
                        fullWidth
                      />
                      <TextField
                        label="Email đăng nhập"
                        value={profileQuery.data.email}
                        disabled
                        fullWidth
                      />
                      <TextField
                        label="Họ và tên (mô phỏng)"
                        value={fullName}
                        onChange={(e) => setFullName(e.target.value)}
                        required
                        fullWidth
                      />
                      <TextField
                        label="Số điện thoại (mô phỏng)"
                        value={phoneNumber}
                        onChange={(e) => setPhoneNumber(e.target.value)}
                        fullWidth
                      />
                      <Typography variant="caption" color="text.secondary">
                        Ngày tạo hồ sơ (giờ VN): {formatVietnamTime(profileQuery.data.createdAt)} ·
                        Cập nhật lần cuối: {formatVietnamTime(profileQuery.data.updatedAt)}
                      </Typography>

                      <Box>
                        <Button
                          type="submit"
                          variant="contained"
                          disabled={updateProfileMutation.isPending}
                        >
                          {updateProfileMutation.isPending ? 'Đang lưu...' : 'Lưu thay đổi hồ sơ'}
                        </Button>
                      </Box>
                    </Stack>
                  </Box>
                )}
              </CardContent>
            </Card>
          )}
        </Stack>
      </Container>
    </Box>
  );
}
