// Trang chủ chọn cổng giúp chuyển nhanh giữa Cổng Khách Hàng và Cổng Quản Trị.
// Cả 2 cổng cùng nằm trong 1 dự án React + TypeScript duy nhất (quyết định LOCKED).
import { Link as RouterLink } from "react-router-dom";
import {
  Box,
  Button,
  Card,
  CardActions,
  CardContent,
  Container,
  Grid,
  Stack,
  Typography,
} from "@mui/material";
import AccountBalanceIcon from "@mui/icons-material/AccountBalance";
import PersonOutlineIcon from "@mui/icons-material/PersonOutline";
import AdminPanelSettingsOutlinedIcon from "@mui/icons-material/AdminPanelSettingsOutlined";
import { BackendStatusBadge } from "../components/BackendStatusBadge";

export function PortalHomePage() {
  return (
    <Container maxWidth="md" sx={{ py: 6 }}>
      <Stack spacing={3} alignItems="center" textAlign="center" mb={5}>
        <Box
          sx={{
            p: 1.5,
            borderRadius: 3,
            bgcolor: "primary.main",
            color: "common.white",
            display: "inline-flex",
          }}
        >
          <AccountBalanceIcon fontSize="large" />
        </Box>
        <Typography variant="h4" color="primary.main">
          BAP Digital Banking System
        </Typography>
        <Typography variant="body1" color="text.secondary" maxWidth={600}>
          Hệ thống ngân hàng số mô phỏng áp dụng mô hình kiến trúc BAP (Modular
          Monolith · Double-entry Ledger · Spring Boot &amp; ReactJS).
        </Typography>
        <BackendStatusBadge />
      </Stack>

      <Grid container spacing={3}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Card
            variant="outlined"
            sx={{ height: "100%", display: "flex", flexDirection: "column" }}
          >
            <CardContent sx={{ flexGrow: 1 }}>
              <Stack direction="row" spacing={1} alignItems="center" mb={1.5}>
                <PersonOutlineIcon color="primary" />
                <Typography variant="h6">Customer Portal</Typography>
              </Stack>
              <Typography variant="body2" color="text.secondary">
                Cổng giao dịch dành cho Khách hàng: Đăng ký, Đăng nhập, Mở tài
                khoản VND, Tra cứu số dư, Chuyển tiền nội bộ và Xem lịch sử giao
                dịch.
              </Typography>
            </CardContent>
            <CardActions sx={{ px: 2, pb: 2 }}>
              <Button
                component={RouterLink}
                to="/customer"
                variant="contained"
                fullWidth
              >
                Vào Cổng Khách Hàng
              </Button>
            </CardActions>
          </Card>
        </Grid>

        <Grid size={{ xs: 12, md: 6 }}>
          <Card
            variant="outlined"
            sx={{ height: "100%", display: "flex", flexDirection: "column" }}
          >
            <CardContent sx={{ flexGrow: 1 }}>
              <Stack direction="row" spacing={1} alignItems="center" mb={1.5}>
                <AdminPanelSettingsOutlinedIcon color="secondary" />
                <Typography variant="h6">Backoffice Portal</Typography>
              </Stack>
              <Typography variant="body2" color="text.secondary">
                Cổng vận hành nội bộ dành cho Quản trị viên (Admin R1): Quản lý
                khách hàng &amp; tài khoản, Nạp tiền mô phỏng qua Sổ cái,
                Khóa/Mở khóa tài khoản, Xem Ledger &amp; Audit Log.
              </Typography>
            </CardContent>
            <CardActions sx={{ px: 2, pb: 2 }}>
              <Button
                component={RouterLink}
                to="/admin"
                variant="outlined"
                color="secondary"
                fullWidth
              >
                Vào Cổng Quản Trị
              </Button>
            </CardActions>
          </Card>
        </Grid>
      </Grid>
    </Container>
  );
}
