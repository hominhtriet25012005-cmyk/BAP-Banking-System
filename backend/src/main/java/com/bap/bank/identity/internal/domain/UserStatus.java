package com.bap.bank.identity.internal.domain;

/** Phân biệt tài khoản đang hoạt động với tài khoản không còn được cấp token mới. */
public enum UserStatus {
    ACTIVE,
    DISABLED
}
