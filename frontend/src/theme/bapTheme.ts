// Shared Material UI theme for BAP Bank (Customer Portal + Backoffice Portal).
// Uses a clean, trustworthy deep-navy and emerald banking palette.
import { createTheme } from '@mui/material/styles';

export const bapTheme = createTheme({
  palette: {
    mode: 'light',
    primary: {
      main: '#0F3D5E', // Deep banking navy
    },
    secondary: {
      main: '#0D9488', // Modern digital-bank teal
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
