package com.bap.bank.identity.internal.application;

import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.identity.IdentityFacade;
import com.bap.bank.identity.UserSummary;
import com.bap.bank.identity.internal.domain.UserAccountEntity;
import com.bap.bank.identity.internal.domain.UserRole;
import com.bap.bank.identity.internal.domain.UserStatus;
import com.bap.bank.identity.internal.infrastructure.UserAccountRepository;
import com.bap.bank.shared.error.BapDomainException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý tài khoản đăng nhập và điều phối việc xác thực trước khi cấp token. */
@Service
public class IdentityService implements IdentityFacade {

    private static final int BCRYPT_MAX_BYTES = 72;
    private static final int MYSQL_DUPLICATE_KEY = 1062;

    private final UserAccountRepository users;
    private final PasswordEncoder passwords;
    private final JwtTokenService tokens;
    private final AuditFacade audit;
    private final String unknownUserHash;

    public IdentityService(UserAccountRepository users, PasswordEncoder passwords,
            JwtTokenService tokens, AuditFacade audit) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.audit = audit;
        // Vẫn so sánh bằng BCrypt khi không tìm thấy email để giảm chênh lệch thời gian phản hồi.
        unknownUserHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional
    public UserSummary createCustomerUser(String email, String rawPassword) {
        String normalizedEmail = normalizeEmail(email);
        if (users.existsByEmail(normalizedEmail)) {
            throw emailAlreadyExists();
        }
        try {
            return summary(insertUser(normalizedEmail, rawPassword, UserRole.CUSTOMER));
        } catch (DataIntegrityViolationException exception) {
            // Mã được sinh tự động khi chèn, nên lỗi trùng khóa MySQL tại đây tương ứng với ràng buộc email duy nhất.
            if (isDuplicateKey(exception)) {
                throw emailAlreadyExists();
            }
            throw exception;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findUserById(Long userId) {
        return users.findById(userId).map(IdentityService::summary);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, UserSummary> findUsersByIds(Collection<Long> userIds) {
        return users.findAllById(userIds).stream().map(IdentityService::summary)
                .collect(Collectors.toUnmodifiableMap(UserSummary::userId, Function.identity()));
    }

    /** Chỉ cấp token khi mật khẩu khớp và tài khoản đang hoạt động. */
    public LoginResult login(String email, String rawPassword, String requestIp) {
        // Hoàn tất tra cứu thông tin đăng nhập trước khi mở giao dịch ghi nhật ký bảo mật riêng.
        UserAccountEntity user = users.findByEmail(normalizeEmail(email)).orElse(null);
        String hash = user == null ? unknownUserHash : user.getPasswordHash();
        boolean passwordMatches = fitsBcrypt(rawPassword) && passwords.matches(rawPassword, hash);

        if (!passwordMatches || user == null || user.getStatus() != UserStatus.ACTIVE) {
            // Trả cùng một lỗi khi tài khoản không tồn tại, bị vô hiệu hóa hoặc sai mật khẩu. Nhật ký không lưu email hay mật khẩu được gửi lên.
            audit.recordSecurityEvent(new AuditEventCommand(user == null ? null : user.getId(),
                    user == null ? null : user.getRole().name(), "LOGIN_FAILED", "USER_ACCOUNT",
                    null, AuditOutcome.FAILURE, requestIp, null));
            throw new BapDomainException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                    "Invalid email or password.");
        }

        return new LoginResult(tokens.issue(user), tokens.expiresInSeconds(),
                new AuthenticatedPrincipal(user.getId(), user.getEmail(), user.getRole().name()));
    }

    void seedDefaultAdmin(String email, String rawPassword) {
        String normalizedEmail = normalizeEmail(email);
        if (users.existsByEmail(normalizedEmail)) {
            return;
        }
        try {
            insertUser(normalizedEmail, rawPassword, UserRole.ADMIN);
        } catch (DataIntegrityViolationException exception) {
            // Một phiên bản ứng dụng khác có thể đã tạo cùng email. Giữ nguyên tài khoản hiện có.
            if (!isDuplicateKey(exception)) {
                throw exception;
            }
        }
    }

    private UserAccountEntity insertUser(String email, String rawPassword, UserRole role) {
        // Từ chối mật khẩu vượt giới hạn byte UTF-8 trước khi BCrypt báo lỗi hoặc cắt bớt dữ liệu.
        if (!fitsBcrypt(rawPassword)) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Password exceeds the supported length.");
        }
        return users.saveAndFlush(new UserAccountEntity(email, passwords.encode(rawPassword), role));
    }

    private static boolean fitsBcrypt(String rawPassword) {
        return rawPassword.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static UserSummary summary(UserAccountEntity user) {
        return new UserSummary(user.getId(), user.getEmail(), user.getRole().name(),
                user.getStatus().name(), user.getCreatedAt());
    }

    private static BapDomainException emailAlreadyExists() {
        return new BapDomainException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS",
                "This email is already registered.");
    }

    private static boolean isDuplicateKey(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getErrorCode() == MYSQL_DUPLICATE_KEY) {
                return true;
            }
        }
        return false;
    }

    /** Chuyển token và thông tin danh tính công khai từ nghiệp vụ đăng nhập sang lớp xử lý REST. */
    public record LoginResult(String accessToken, long expiresInSeconds, AuthenticatedPrincipal user) {
    }
}
