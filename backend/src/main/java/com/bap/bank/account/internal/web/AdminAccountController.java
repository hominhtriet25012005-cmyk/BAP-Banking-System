package com.bap.bank.account.internal.web;

import com.bap.bank.account.AccountSummary;
import com.bap.bank.account.internal.application.AccountService;
import com.bap.bank.account.internal.domain.AccountStatus;
import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.shared.web.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AdminAccountController {

    private static final Set<String> SORTABLE_FIELDS = Set.of(
            "id", "customerId", "accountNumber", "currency", "status", "createdAt", "updatedAt");

    private final AccountService accounts;

    public AdminAccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public PageResponse<AccountSummary> listAdminAccounts(@RequestParam(required = false) String status,
            @RequestParam(required = false) String accountNumber,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Sort sort = pageable.getSort();
        if (sort.stream().anyMatch(order -> !SORTABLE_FIELDS.contains(order.getProperty()))) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid account sort field.");
        }
        // Dùng mã tài khoản để giữ thứ tự phân trang ổn định khi trường sắp xếp chính có giá trị trùng.
        if (sort.getOrderFor("id") == null) {
            sort = sort.and(Sort.by(Sort.Direction.DESC, "id"));
        }
        Pageable boundedPage = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100), sort);
        return accounts.listAdminAccounts(status, accountNumber, boundedPage);
    }

    @PatchMapping("/{accountId}/status")
    public AccountSummary updateAccountStatus(Authentication authentication, @PathVariable Long accountId,
            @Valid @RequestBody UpdateAccountStatusRequest request, HttpServletRequest servletRequest) {
        AuthenticatedPrincipal admin = AuthenticatedPrincipal.from(authentication);
        return accounts.updateAccountStatus(admin.userId(), admin.role(), accountId,
                AccountStatus.valueOf(request.status()), request.reason(), servletRequest.getRemoteAddr());
    }

    public record UpdateAccountStatusRequest(@NotBlank @Pattern(regexp = "ACTIVE|FROZEN") String status,
            @NotBlank String reason) {
    }
}
