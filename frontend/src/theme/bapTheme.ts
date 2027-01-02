// Bộ giao diện Material UI dùng chung cho cả Customer Portal và Backoffice Portal của BAP Bank.
// Dùng tông màu xanh hải quân (navy) và xanh ngọc tạo cảm giác ngân hàng số hiện đại.
import { createTheme } from '@mui/material/styles';

export const bapTheme = createTheme({
  palette: {
    mode: 'light',
    primary: {
      main: '#0F3D5E', // Màu xanh hải quân chủ đạo của ngân hàng
    },
    secondary: {
      main: '#0D9488', // Màu xanh ngọc dùng cho Cổng Quản Trị (Backoffice)
    },
    background: {
      default: '#F4F7FA',
      paper: '#FFFFFF',
    },
  },
  shape: {
    borderRadius: 10,
  },
  typography: {
    fontFamily: '"Inter", "Segoe UI", Roboto, Helvetica, Arial, sans-serif',
    h4: { fontWeight: 700 },
    h5: { fontWeight: 700 },
    h6: { fontWeight: 600 },
  },
});
