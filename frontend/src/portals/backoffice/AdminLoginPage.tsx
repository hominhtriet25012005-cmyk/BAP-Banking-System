// Trang đăng nhập Cổng Quản Trị (POST /api/v1/auth/login).
// Yêu cầu vai trò ADMIN; ngoài kiểm tra ở UI, Backend luôn tự kiểm tra RBAC độc lập ở mọi API /admin/**.
import { useState, type FormEvent } from 'react';
import { Link as RouterLink, useNavigate } from 'react-router-dom';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Container,
  Link,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import { extractApiErrorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';

export function AdminLoginPage() {
  const { login, logout } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const principal = await login({ email: email.trim(), password });
      if (principal.role !== 'ADMIN') {
        logout();
        setError('Tài khoản khách hàng không có quyền vào Cổng Quản Trị (ADMIN).');
        return;
      }
      navigate('/admin', { replace: true });
    } catch (err) {
      setError(extractApiErrorMessage(err));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Container maxWidth="sm" sx={{ py: 6 }}>
      <Card variant="outlined">
        <CardContent sx={{ p: 4 }}>
          <Typography variant="h5" color="secondary.main" gutterBottom>
            Đăng nhập Cổng Quản Trị (Backoffice)
          </Typography>
          <Typography variant="body2" color="text.secondary" mb={3}>
            Dành riêng cho Quản trị viên (ADMIN) vận hành mô phỏng BAP Bank.
          </Typography>

          {error && (
            <Alert severity="error" sx={{ mb: 2 }}>
              {error}
            </Alert>
          )}

          <Box component="form" onSubmit={handleSubmit}>
            <Stack spacing={2.5}>
              <TextField
                label="Email Quản trị viên"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
                fullWidth
              />
              <TextField
                label="Mật khẩu"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                fullWidth
              />
              <Button
                type="submit"
                variant="contained"
                color="secondary"
                size="large"
                disabled={submitting}
              >
                {submitting ? 'Đang xác thực...' : 'Đăng nhập Quản trị'}
              </Button>
            </Stack>
          </Box>

          <Box mt={3}>
            <Link component={RouterLink} to="/" underline="hover">
              Về trang chọn cổng
            </Link>
          </Box>
        </CardContent>
      </Card>
    </Container>
  );
}
