package com.bap.bank.transaction.internal.application;

import com.bap.bank.shared.error.BapDomainException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class IdempotencyKeyValidator {

    private static final Pattern PRINTABLE_ASCII = Pattern.compile("[ -~]{1,128}");

    public void validate(String key) {
        // Giữ nguyên chữ hoa, chữ thường và khoảng trắng của khóa để khớp với collation của V3.
        if (key == null || key.isBlank() || !PRINTABLE_ASCII.matcher(key).matches()) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Idempotency-Key must contain 1 to 128 printable ASCII characters and cannot be blank.");
        }
    }

    public String normalizeDescription(String description) {
        String trimmed = description == null ? "" : description.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public String hashDeposit(Long targetAccountId, BigDecimal amount, String description) {
        // Đặt mô tả ở cuối để ký tự xuống dòng trong mô tả không làm nhập nhằng ranh giới hai trường số.
        String canonical = "DEPOSIT\n" + targetAccountId + "\n" + amount.toPlainString() + "\n"
                + (description == null ? "" : description);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
