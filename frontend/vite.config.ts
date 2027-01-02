// Cấu hình Vite cho Frontend BAP Bank (gồm cả Customer Portal và Backoffice Portal).
// Chạy cục bộ tại http://localhost:5173 và gọi API Spring Boot tại http://localhost:8080.
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    strictPort: true, // Báo lỗi ngay nếu cổng 5173 đang bận để không lệch cấu hình CORS ở Backend.
  },
});
