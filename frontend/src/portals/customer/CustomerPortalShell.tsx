// Customer Portal layout shell (Slice 0 Walking Skeleton).
// Feature screens (Login, Register, Accounts, Transfer, History) will be mounted here in Slices 1–4.
import { Link as RouterLink } from 'react-router-dom';
import {
  AppBar,
  Box,
  Button,
  Card,
  CardContent,
  Container,
  Stack,
  Toolbar,
  Typography,
} from '@mui/material';
import { BackendStatusBadge } from '../../components/BackendStatusBadge';

export function CustomerPortalShell() {
  return (
    <Box>
      <AppBar position="static" color="primary" elevation={0}>
        <Toolbar>
          <Typography variant="h6" sx={{ flexGrow: 1 }}>
            BAP Bank · Cổng Khách Hàng
          </Typography>
          <Button color="inherit" component={RouterLink} to="/">
            Đổi Cổng
          </Button>
        </Toolbar>
      </AppBar>

      <Container maxWidth="md" sx={{ py: 4 }}>
        <Stack spacing={3}>
          <BackendStatusBadge />
          <Card variant="outlined">
            <CardContent>
              <Typography variant="h6" gutterBottom>
                Khung giao diện Customer Portal đã sẵn sàng (Slice 0)
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Các màn hình nghiệp vụ sẽ lần lượt được tích hợp theo từng Vertical Slice:
                Đăng ký &amp; Đăng nhập JWT (Slice 1) → Mở tài khoản &amp; Số dư (Slice 2) →
                Chuyển tiền nội bộ VND (Slice 3) → Lịch sử giao dịch (Slice 4).
              </Typography>
            </CardContent>
          </Card>
        </Stack>
      </Container>
    </Box>
  );
}
