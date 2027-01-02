// Mandatory simulation disclaimer banner displayed across BOTH portals.
// Per AGENTS.md Section 1, BAP Bank UI must clearly state that no real money or real accounts exist.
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
