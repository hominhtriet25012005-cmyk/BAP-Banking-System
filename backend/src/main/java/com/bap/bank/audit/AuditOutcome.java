package com.bap.bank.audit;

/** Các giá trị cố định phân biệt thao tác thất bại với yêu cầu bị từ chối do thiếu quyền. */
public enum AuditOutcome {
    SUCCESS,
    FAILURE,
    DENIED
}
