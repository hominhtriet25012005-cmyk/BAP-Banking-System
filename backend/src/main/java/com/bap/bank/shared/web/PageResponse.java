package com.bap.bank.shared.web;

import java.util.List;

/** Định nghĩa cấu trúc phân trang REST riêng để phản hồi ổn định khi cách Spring Data chuyển Page thành JSON thay đổi. */
public record PageResponse<T>(List<T> items, int page, int size, long totalElements, int totalPages) {
    public PageResponse {
        items = List.copyOf(items);
    }
}
