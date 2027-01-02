// Khung giao diện Cổng Khách Hàng sau khi đăng nhập (Slice 1 + Slice 2).
// Gồm 2 tab: (1) Tài khoản & Số dư VND (mở tài khoản mới, xem số dư) và (2) Hồ sơ cá nhân.
import { useEffect, useState, type FormEvent } from 'react';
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
  Stack,
  Tab,
  Tabs,
  TextField,
  Toolbar,
  Typography,
} from '@mui/material';
import AccountBalanceWalletOutlinedIcon from '@mui/icons-material/AccountBalanceWalletOutlined';
import AddCircleOutlineIcon from '@mui/icons-material/AddCircleOutline';
import {
  extractApiErrorMessage,
  fetchMyAccountsApi,
  fetchMyProfileApi,
  formatVietnamTime,
  formatVnd,
  openAccountApi,
  updateMyProfileApi,
} from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { BackendStatusBadge } from '../../components/BackendStatusBadge';

export function CustomerPortalShell() {
  const { user, isLoadingSession, logout } = useAuth();
  const queryClient = useQueryClient();

  // Tab 0: Tài khoản & Số dư, Tab 1: Hồ sơ cá nhân
  const [activeTab, setActiveTab] = useState(0);

  // Trạng thái form hồ sơ cá nhân
  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [saveMessage, setSaveMessage] = useState<string | null>(null);
  const [saveError, setSaveError] = useState<string | null>(null);

  // Thông báo khi mở tài khoản ngân hàng mới
  const [accountMessage, setAccountMessage] = useState<string | null>(null);
  const [accountError, setAccountError] = useState<string | null>(null);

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
            <Tabs value={activeTab} onChange={(_, next) => setActiveTab(next)}>
              <Tab label="Tài khoản & Số dư" />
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

          {/* Tab 1: Xem và cập nhật hồ sơ khách hàng */}
          {activeTab === 1 && (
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
