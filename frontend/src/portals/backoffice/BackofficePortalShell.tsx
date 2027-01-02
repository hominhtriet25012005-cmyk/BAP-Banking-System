// Khung giao diện Cổng Quản Trị sau khi đăng nhập (Slice 1: bảng danh sách khách hàng qua GET /api/v1/admin/customers).
// Các chức năng Tài khoản, Nạp tiền mô phỏng, Sổ cái và Audit Log sẽ được gắn thêm ở Slice 2–4.
import { useState } from 'react';
import { Link as RouterLink, Navigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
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
  extractApiErrorMessage,
  fetchAdminCustomersApi,
  formatVietnamTime,
} from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { BackendStatusBadge } from '../../components/BackendStatusBadge';

export function BackofficePortalShell() {
  const { user, isLoadingSession, logout } = useAuth();
  const [searchInput, setSearchInput] = useState('');
  const [appliedQuery, setAppliedQuery] = useState('');
  const [page, setPage] = useState(0);
  const [rowsPerPage, setRowsPerPage] = useState(10);

  const customersQuery = useQuery({
    queryKey: ['admin-customers', appliedQuery, page, rowsPerPage],
    queryFn: () => fetchAdminCustomersApi(appliedQuery, page, rowsPerPage),
    enabled: user?.role === 'ADMIN',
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

          <Card variant="outlined">
            <CardContent sx={{ p: 3 }}>
              <Stack
                direction={{ xs: 'column', sm: 'row' }}
                justifyContent="space-between"
                alignItems={{ xs: 'stretch', sm: 'center' }}
                spacing={2}
                mb={3}
              >
                <Typography variant="h6">
                  Danh sách Khách hàng (Slice 1 — RBAC ADMIN)
                </Typography>
                <Stack direction="row" spacing={1}>
                  <TextField
                    size="small"
                    placeholder="Tìm theo họ tên..."
                    value={searchInput}
                    onChange={(e) => setSearchInput(e.target.value)}
                  />
                  <Button
                    variant="contained"
                    color="secondary"
                    onClick={() => {
                      setPage(0);
                      setAppliedQuery(searchInput);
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
                    onPageChange={(_, newPage) => setPage(newPage)}
                    onRowsPerPageChange={(e) => {
                      setRowsPerPage(parseInt(e.target.value, 10));
                      setPage(0);
                    }}
                  />
                </>
              )}
            </CardContent>
          </Card>
        </Stack>
      </Container>
    </Box>
  );
}
