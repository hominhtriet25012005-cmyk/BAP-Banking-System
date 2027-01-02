package com.bap.bank.customer.internal.application;

import com.bap.bank.customer.CustomerFacade;
import com.bap.bank.customer.CustomerSummary;
import com.bap.bank.customer.internal.domain.CustomerProfileEntity;
import com.bap.bank.customer.internal.infrastructure.CustomerProfileRepository;
import com.bap.bank.identity.IdentityFacade;
import com.bap.bank.identity.UserSummary;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.shared.web.PageResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Điều phối đăng ký và cập nhật hồ sơ. Mọi thao tác với danh tính đi qua API công khai của Identity. */
@Service
@Transactional(readOnly = true)
public class CustomerService implements CustomerFacade {

    private final CustomerProfileRepository profiles;
    private final IdentityFacade identities;

    public CustomerService(CustomerProfileRepository profiles, IdentityFacade identities) {
        this.profiles = profiles;
        this.identities = identities;
    }

    // Identity tham gia cùng giao dịch để việc tạo tài khoản cũng được hoàn tác nếu lưu hồ sơ thất bại.
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        UserSummary user = identities.createCustomerUser(request.email(), request.password());
        CustomerProfileEntity profile = profiles.save(
                new CustomerProfileEntity(user.userId(), request.fullName(), request.phoneNumber()));
        return new RegisterResponse(user.userId(), profile.getId(), user.email(), profile.getFullName(), user.role());
    }

    @Override
    public Long findCustomerIdByUserId(Long userId) {
        return requireProfile(userId).getId();
    }

    @Override
    public CustomerSummary findCustomerSummaryByUserId(Long userId) {
        CustomerProfileEntity profile = requireProfile(userId);
        return summarize(profile, requireIdentity(userId));
    }

    public CustomerSummary getMyProfile(Long userId) {
        return findCustomerSummaryByUserId(userId);
    }

    // Giữ hồ sơ dưới sự quản lý của JPA đến cuối giao dịch để các thay đổi liên hệ được lưu cùng nhau.
    @Transactional
    public CustomerSummary updateMyProfile(Long userId, UpdateProfileRequest request) {
        CustomerProfileEntity profile = requireProfile(userId);
        UserSummary user = requireIdentity(userId);
        profile.updateContactDetails(request.fullName(), request.phoneNumber());
        return summarize(profile, user);
    }

    public PageResponse<CustomerSummary> listCustomers(String query, Pageable pageable) {
        Page<CustomerProfileEntity> page = query == null || query.isBlank()
                ? profiles.findAll(pageable)
                : profiles.findByFullNameContainingIgnoreCase(query.strip(), pageable);
        // Tra cứu danh tính theo lô cho trang hiện tại để tránh JOIN qua ranh giới mô-đun và tránh truy vấn từng dòng.
        Map<Long, UserSummary> users = page.isEmpty() ? Map.of() : identities.findUsersByIds(
                page.getContent().stream().map(CustomerProfileEntity::getUserId).toList());
        Page<CustomerSummary> summaries = page.map(profile -> summarize(profile, users.get(profile.getUserId())));
        return new PageResponse<>(summaries.getContent(), summaries.getNumber(), summaries.getSize(),
                summaries.getTotalElements(), summaries.getTotalPages());
    }

    private CustomerProfileEntity requireProfile(Long userId) {
        return profiles.findByUserId(userId).orElseThrow(CustomerService::customerNotFound);
    }

    private UserSummary requireIdentity(Long userId) {
        return identities.findUserById(userId).orElseThrow(CustomerService::customerNotFound);
    }

    private static BapDomainException customerNotFound() {
        return new BapDomainException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Customer profile not found.");
    }

    private static CustomerSummary summarize(CustomerProfileEntity profile, UserSummary user) {
        // Thiếu danh tính là dấu hiệu dữ liệu không nhất quán vì đăng ký lưu cả hai bản ghi trong cùng giao dịch.
        if (user == null) {
            throw new IllegalStateException("Customer profile has no corresponding identity.");
        }
        return new CustomerSummary(profile.getId(), profile.getUserId(), user.email(), profile.getFullName(),
                profile.getPhoneNumber(), profile.getCreatedAt(), profile.getUpdatedAt());
    }

    public record RegisterRequest(@NotBlank @Email @Size(max = 191) String email,
            @NotBlank @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password,
            @NotBlank @Size(max = 150) String fullName, @Size(max = 20) String phoneNumber) {

        // Ghi đè toString để mật khẩu không xuất hiện trong log hoặc thông tin chẩn đoán.
        @Override
        public String toString() {
            return "RegisterRequest[credentials=<redacted>]";
        }
    }

    public record RegisterResponse(Long userId, Long customerId, String email, String fullName, String role) {
    }

    public record UpdateProfileRequest(@NotBlank @Size(max = 150) String fullName,
            @Size(max = 20) String phoneNumber) {
    }
}
