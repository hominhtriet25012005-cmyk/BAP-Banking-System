// Điểm khởi chạy ứng dụng React: gắn Theme Material UI và QueryClient của TanStack Query.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { CssBaseline, ThemeProvider } from '@mui/material';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { bapTheme } from './theme/bapTheme';
import { App } from './App';

// Dùng chung 1 QueryClient để quản lý cache dữ liệu API cho cả 2 cổng giao diện.
const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      refetchOnWindowFocus: false,
      retry: 1,
    },
  },
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <ThemeProvider theme={bapTheme}>
      <CssBaseline />
      <QueryClientProvider client={queryClient}>
        <App />
      </QueryClientProvider>
    </ThemeProvider>
  </StrictMode>
);
