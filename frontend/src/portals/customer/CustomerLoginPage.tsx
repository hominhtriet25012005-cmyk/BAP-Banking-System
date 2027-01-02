// Trang đăng nhập Cổng Khách Hàng (POST /api/v1/auth/login).
// Nếu tài khoản có vai trò ADMIN thì chặn ở UI và hướng dẫn sang Cổng Quản Trị.
import { useState, type FormEvent } from 'react';
import { Link as RouterLink, useLocation, useNavigate } from 'react-router-dom';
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

export function CustomerLoginPage() {
  const { login, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const registeredEmail = (location.state as { registeredEmail?: string } | null)?.registeredEmail;

  const [email, setEmail] = useState(registeredEmail ?? '');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const principal = await login({ email: email.trim(), password });
      if (principal.role !== 'CUSTOMER') {
        logout();
        setError('Tài khoản này có vai trò ADMIN. Vui lòng đăng nhập tại Cổng Quản Trị.');
        return;
      }
      navigate('/customer', { replace: true });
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
          <Typography variant="h5" color="primary.main" gutterBottom>
            Đăng nhập Cổng Khách Hàng
          </Typography>
          <Typography variant="body2" color="text.secondary" mb={3}>
            Sử dụng tài khoản Khách hàng BAP Bank (mô phỏng).
          </Typography>

          {registeredEmail && (
            <Alert severity="success" sx={{ mb: 2 }}>
              Đăng ký thành công cho <strong>{registeredEmail}</strong>! Mời bạn đăng nhập.
            </Alert>
          )}
          {error && (
            <Alert severity="error" sx={{ mb: 2 }}>
              {error}
            </Alert>
          )}

          <Box component="form" onSubmit={handleSubmit}>
            <Stack spacing={2.5}>
              <TextField
                label="Email"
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
              <Button type="submit" variant="contained" size="large" disabled={submitting}>
                {submitting ? 'Đang đăng nhập...' : 'Đăng nhập'}
              </Button>
            </Stack>
          </Box>

          <Stack direction="row" justifyContent="space-between" mt={3}>
            <Link component={RouterLink} to="/customer/register" underline="hover">
              Chưa có tài khoản? Đăng ký ngay
            </Link>
            <Link component={RouterLink} to="/" underline="hover">
              Về trang chọn cổng
            </Link>
          </Stack>
        </CardContent>
      </Card>
    </Container>
  );
}
