// Thanh cảnh báo ngân hàng mô phỏng bắt buộc hiển thị trên cả 2 cổng giao diện.
// Theo AGENTS.md Mục 1: UI phải nói rõ BAP Bank không dùng tiền thật hay tài khoản thật.
import { Alert, Box } from '@mui/material';
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined';

export function SimulationBanner() {
  return (
    <Box sx={{ width: '100%' }}>
      <Alert
        severity="info"
        icon={<InfoOutlinedIcon fontSize="small" />}
        sx={{
          borderRadius: 0,
          justifyContent: 'center',
          py: 0.5,
          bgcolor: '#E0F2FE',
          color: '#0C4A6E',
          fontWeight: 500,
        }}
      >
        BAP Bank là hệ thống ngân hàng số MÔ PHỎNG phục vụ nghiên cứu kiến trúc phần mềm — Không sử dụng tiền thật, tài khoản ngân hàng thật hay CCCD thật.
      </Alert>
    </Box>
  );
}
