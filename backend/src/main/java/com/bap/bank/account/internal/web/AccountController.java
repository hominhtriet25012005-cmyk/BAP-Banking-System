package com.bap.bank.account.internal.web;

import com.bap.bank.account.AccountSummary;
import com.bap.bank.account.internal.application.AccountService;
import com.bap.bank.account.internal.application.AccountService.AccountNumberCollisionException;
import com.bap.bank.identity.AuthenticatedPrincipal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private static final int MAX_OPEN_ATTEMPTS = 3;

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OpenAccountResponse openAccount(Authentication authentication) {
        Long userId = AuthenticatedPrincipal.from(authentication).userId();
        // Gọi qua bean dịch vụ để mỗi lần thử cấp số mới bắt đầu sau khi giao dịch trước đã hoàn tác.
        for (int attempt = 1; ; attempt++) {
            try {
                AccountSummary account = accounts.openAccount(userId);
                return new OpenAccountResponse(account.accountId(), account.accountNumber(), account.currency(),
                        account.status(), account.balance(), account.createdAt());
            } catch (AccountNumberCollisionException exception) {
                if (attempt == MAX_OPEN_ATTEMPTS) {
                    throw exception;
                }
            }
        }
    }

    @GetMapping
    public List<AccountSummary> listMyAccounts(Authentication authentication) {
        return accounts.listMyAccounts(AuthenticatedPrincipal.from(authentication).userId());
    }

    @GetMapping("/{accountId}")
    public AccountSummary getMyAccount(Authentication authentication, @PathVariable Long accountId) {
        return accounts.getMyAccount(AuthenticatedPrincipal.from(authentication).userId(), accountId);
    }

    /** Giữ đúng tập trường đã công bố cho phản hồi mở tài khoản. */
    public record OpenAccountResponse(Long accountId, String accountNumber, String currency, String status,
            String balance, Instant createdAt) {
    }
}
