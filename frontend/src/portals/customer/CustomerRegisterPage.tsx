// Trang tự đăng ký tài khoản Khách hàng (POST /api/v1/auth/register).
// Backend sẽ tạo đồng thời user_account (ROLE_CUSTOMER) và customer_profile trong cùng 1 transaction.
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
import { extractApiErrorMessage, registerCustomerApi } from '../../api/client';

export function CustomerRegisterPage() {
  const navigate = useNavigate();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await registerCustomerApi({
        fullName: fullName.trim(),
        email: email.trim(),
        phoneNumber: phoneNumber.trim() || undefined,
        password,
      });
      navigate('/customer/login', {
        state: { registeredEmail: email.trim() },
      });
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
            Đăng ký tài khoản Khách hàng
          </Typography>
          <Typography variant="body2" color="text.secondary" mb={3}>
            Chỉ dùng thông tin mô phỏng (không nhập CCCD hay dữ liệu ngân hàng thật).
          </Typography>

          {error && (
            <Alert severity="error" sx={{ mb: 2 }}>
              {error}
            </Alert>
          )}

          <Box component="form" onSubmit={handleSubmit}>
            <Stack spacing={2.5}>
              <TextField
                label="Họ và tên (mô phỏng)"
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                required
                fullWidth
                inputProps={{ maxLength: 150 }}
              />
              <TextField
                label="Email đăng nhập"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
                fullWidth
              />
              <TextField
                label="Số điện thoại mô phỏng (không bắt buộc)"
                value={phoneNumber}
                onChange={(e) => setPhoneNumber(e.target.value)}
                fullWidth
                inputProps={{ maxLength: 20 }}
              />
              <TextField
                label="Mật khẩu (tối thiểu 8 ký tự)"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                fullWidth
                inputProps={{ minLength: 8 }}
              />
              <Button type="submit" variant="contained" size="large" disabled={submitting}>
                {submitting ? 'Đang tạo tài khoản...' : 'Tạo tài khoản Khách hàng'}
              </Button>
            </Stack>
          </Box>

          <Stack direction="row" justifyContent="space-between" mt={3}>
            <Link component={RouterLink} to="/customer/login" underline="hover">
              Đã có tài khoản? Đăng nhập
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
