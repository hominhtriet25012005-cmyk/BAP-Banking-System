// Bộ định tuyến gốc (Router) gộp chung Customer Portal (/customer) và Backoffice Portal (/admin).
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { Box } from '@mui/material';
import { AuthProvider } from './auth/AuthContext';
import { SimulationBanner } from './components/SimulationBanner';
import { PortalHomePage } from './pages/PortalHomePage';
import { CustomerLoginPage } from './portals/customer/CustomerLoginPage';
import { CustomerRegisterPage } from './portals/customer/CustomerRegisterPage';
import { CustomerPortalShell } from './portals/customer/CustomerPortalShell';
import { AdminLoginPage } from './portals/backoffice/AdminLoginPage';
import { BackofficePortalShell } from './portals/backoffice/BackofficePortalShell';

export function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Box sx={{ minHeight: '100vh', bgcolor: 'background.default' }}>
          {/* Luôn hiển thị thanh cảnh báo ngân hàng mô phỏng trên mọi trang */}
          <SimulationBanner />
          <Routes>
            <Route path="/" element={<PortalHomePage />} />
            <Route path="/customer/login" element={<CustomerLoginPage />} />
            <Route path="/customer/register" element={<CustomerRegisterPage />} />
            <Route path="/customer/*" element={<CustomerPortalShell />} />
            <Route path="/admin/login" element={<AdminLoginPage />} />
            <Route path="/admin/*" element={<BackofficePortalShell />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Box>
      </BrowserRouter>
    </AuthProvider>
  );
}
