// Root application router combining Customer Portal (/customer) and Backoffice Portal (/admin).
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { Box } from '@mui/material';
import { SimulationBanner } from './components/SimulationBanner';
import { PortalHomePage } from './pages/PortalHomePage';
import { CustomerPortalShell } from './portals/customer/CustomerPortalShell';
import { BackofficePortalShell } from './portals/backoffice/BackofficePortalShell';

export function App() {
  return (
    <BrowserRouter>
      <Box sx={{ minHeight: '100vh', bgcolor: 'background.default' }}>
        {/* Always show simulation disclaimer on every route */}
        <SimulationBanner />
        <Routes>
          <Route path="/" element={<PortalHomePage />} />
          <Route path="/customer/*" element={<CustomerPortalShell />} />
          <Route path="/admin/*" element={<BackofficePortalShell />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Box>
    </BrowserRouter>
  );
}
