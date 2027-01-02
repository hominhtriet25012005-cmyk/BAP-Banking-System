// Khung giao diện Cổng Khách Hàng sau khi đăng nhập (Slice 1: phiên JWT + xem/sửa hồ sơ GET/PATCH).
// Các màn hình Tài khoản ngân hàng, Số dư và Chuyển tiền sẽ được bổ sung ở Slice 2 và Slice 3.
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
  CircularProgress,
  Container,
  Stack,
  TextField,
  Toolbar,
  Typography,
} from '@mui/material';
import {
  extractApiErrorMessage,
  fetchMyProfileApi,
  formatVietnamTime,
  updateMyProfileApi,
} from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { BackendStatusBadge } from '../../components/BackendStatusBadge';

export function CustomerPortalShell() {
  const { user, isLoadingSession, logout } = useAuth();
  const queryClient = useQueryClient();

  const [fullName, setFullName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [saveMessage, setSaveMessage] = useState<string | null>(null);
  const [saveError, setSaveError] = useState<string | null>(null);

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

  const updateMutation = useMutation({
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
    updateMutation.mutate({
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

      <Container maxWidth="md" sx={{ py: 4 }}>
        <Stack spacing={3}>
          <BackendStatusBadge />

          <Card variant="outlined">
            <CardContent sx={{ p: 3 }}>
              <Typography variant="h6" gutterBottom>
                Hồ sơ Khách hàng (Slice 1 — Xác thực JWT thật)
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
                        disabled={updateMutation.isPending}
                      >
                        {updateMutation.isPending ? 'Đang lưu...' : 'Lưu thay đổi hồ sơ'}
                      </Button>
                    </Box>
                  </Stack>
                </Box>
              )}
            </CardContent>
          </Card>
        </Stack>
      </Container>
    </Box>
  );
}
