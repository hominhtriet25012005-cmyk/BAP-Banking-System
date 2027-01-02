// Backoffice Portal layout shell (Slice 0 Walking Skeleton).
// Backend RBAC strictly enforces ADMIN privileges regardless of frontend navigation visibility.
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

export function BackofficePortalShell() {
  return (
    <Box>
      <AppBar position="static" color="secondary" elevation={0}>
        <Toolbar>
          <Typography variant="h6" sx={{ flexGrow: 1 }}>
            BAP Bank · Cổng Quản Trị (Backoffice)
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
                Khung giao diện Backoffice Portal đã sẵn sàng (Slice 0)
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Phạm vi Admin Release 1: Danh sách khách hàng &amp; tài khoản, Nạp tiền mô phỏng
                qua Sổ cái kép (SIMULATED_CASH), Khóa/Mở khóa tài khoản, Danh sách giao dịch,
                Xem Sổ cái (Ledger) và Nhật ký kiểm toán (Audit Log).
              </Typography>
            </CardContent>
          </Card>
        </Stack>
      </Container>
    </Box>
  );
}
