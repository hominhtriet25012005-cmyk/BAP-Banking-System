package com.bap.bank.audit;

/** Cung cấp hai cách ghi nhật ký với phạm vi giao dịch riêng và ẩn cách lưu dữ liệu. */
public interface AuditFacade {

    // Nếu ghi nhật ký bắt buộc thất bại, chuyển tiếp lỗi để hoàn tác thao tác nghiệp vụ của bên gọi.
    void recordInCurrentTransaction(AuditEventCommand command);

    // Ghi sự kiện bảo mật trong giao dịch riêng để lỗi ghi nhật ký không làm thay đổi phản hồi 401 hoặc 403.
    void recordSecurityEvent(AuditEventCommand command);
}
