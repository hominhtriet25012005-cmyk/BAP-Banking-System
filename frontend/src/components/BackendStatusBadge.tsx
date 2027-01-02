// Live Backend connectivity badge used in Slice 0 (Walking Skeleton).
// Uses TanStack Query to call GET /api/v1/system/info and renders UTC time in Asia/Ho_Chi_Minh.
import { useQuery } from '@tanstack/react-query';
import { Chip, Stack, Typography } from '@mui/material';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import ErrorOutlineIcon from '@mui/icons-material/ErrorOutline';
import { fetchSystemInfo, formatVietnamTime } from '../api/client';

export function BackendStatusBadge() {
  const { data, isLoading, isError } = useQuery({
    queryKey: ['system-info'],
    queryFn: fetchSystemInfo,
    retry: 1,
    refetchInterval: 30_000,
  });

  if (isLoading) {
    return <Chip label="Đang kiểm tra kết nối Backend..." size="small" />;
  }

  if (isError || !data) {
    return (
      <Chip
        icon={<ErrorOutlineIcon />}
        color="warning"
        size="small"
        label="Backend chưa bật (chạy tại localhost:8080)"
      />
    );
  }

  return (
    <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} alignItems="center">
      <Chip
        icon={<CheckCircleOutlineIcon />}
        color="success"
        size="small"
        label={`Đã kết nối ${data.service} (${data.currency} · Mô phỏng)`}
      />
      <Typography variant="caption" color="text.secondary">
        Giờ máy chủ (VN): {formatVietnamTime(data.serverTimeUtc)}
      </Typography>
    </Stack>
  );
}
