package com.bap.bank.account.internal.application;

import com.bap.bank.account.AccountFacade;
import com.bap.bank.account.AccountSummary;
import com.bap.bank.account.LockedAccount;
import com.bap.bank.account.internal.domain.AccountStatus;
import com.bap.bank.account.internal.domain.BankAccountEntity;
import com.bap.bank.account.internal.infrastructure.BankAccountRepository;
import com.bap.bank.audit.AuditEventCommand;
import com.bap.bank.audit.AuditFacade;
import com.bap.bank.audit.AuditOutcome;
import com.bap.bank.customer.CustomerFacade;
import com.bap.bank.ledger.LedgerFacade;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.shared.web.PageResponse;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AccountService implements AccountFacade {

    private static final int MYSQL_DUPLICATE_KEY = 1062;
    private static final long ACCOUNT_NUMBER_SPACE = 10_000_000_000L;

    private final BankAccountRepository accounts;
    private final CustomerFacade customers;
    private final LedgerFacade ledger;
    private final AuditFacade audit;

    public AccountService(BankAccountRepository accounts, CustomerFacade customers, LedgerFacade ledger,
            AuditFacade audit) {
        this.accounts = accounts;
        this.customers = customers;
        this.ledger = ledger;
        this.audit = audit;
    }

    @Transactional
    public AccountSummary openAccount(Long userId) {
        Long customerId = customers.findCustomerIdByUserId(userId);
        String accountNumber = String.format(Locale.ROOT, "BAP%010d",
                ThreadLocalRandom.current().nextLong(ACCOUNT_NUMBER_SPACE));
        BankAccountEntity account;
        try {
            account = accounts.saveAndFlush(new BankAccountEntity(customerId, accountNumber));
        } catch (DataIntegrityViolationException exception) {
            // Khóa chính tự tăng, nên lỗi trùng khi chèn tài khoản là do số tài khoản đã được cấp.
            for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql && sql.getErrorCode() == MYSQL_DUPLICATE_KEY) {
                    throw new AccountNumberCollisionException(exception);
                }
            }
            throw exception;
        }
        // Tạo số dư ngay trong giao dịch mở tài khoản để tránh lưu tài khoản thiếu dữ liệu sổ cái.
        ledger.provisionCustomerAccount(account.getId());
        return summarize(account, BigDecimal.ZERO);
    }

    public List<AccountSummary> listMyAccounts(Long userId) {
        Long customerId = customers.findCustomerIdByUserId(userId);
        List<BankAccountEntity> ownedAccounts = accounts.findByCustomerIdOrderByIdAsc(customerId);
        Map<Long, BigDecimal> balances = readBalances(ownedAccounts);
        return ownedAccounts.stream().map(account -> summarize(account, balances.get(account.getId()))).toList();
    }

    public AccountSummary getMyAccount(Long userId, Long accountId) {
        Long customerId = customers.findCustomerIdByUserId(userId);
        BankAccountEntity account = accounts.findByIdAndCustomerId(accountId, customerId)
                .orElseThrow(AccountService::accountNotFound);
        return summarize(account, ledger.findBalanceByBankAccountId(accountId));
    }

    public PageResponse<AccountSummary> listAdminAccounts(String status, String accountNumber, Pageable pageable) {
        AccountStatus statusFilter = parseStatusFilter(status);
        String numberFilter = accountNumber == null || accountNumber.isBlank() ? null : accountNumber.strip();
        Page<BankAccountEntity> page = accounts.findAdminAccounts(statusFilter, numberFilter, pageable);
        Map<Long, BigDecimal> balances = readBalances(page.getContent());
        Page<AccountSummary> summaries = page.map(account -> summarize(account, balances.get(account.getId())));
        return new PageResponse<>(summaries.getContent(), summaries.getNumber(), summaries.getSize(),
                summaries.getTotalElements(), summaries.getTotalPages());
    }

    @Transactional
    public AccountSummary updateAccountStatus(Long adminUserId, String adminRole, Long accountId,
            AccountStatus targetStatus, String reason, String requestIp) {
        // Thao tác quản trị dùng cùng khóa hàng với giao dịch tiền để kiểm tra trạng thái sau khi lấy khóa.
        BankAccountEntity account = requireAccountForUpdate(accountId);
        if (account.getStatus() == targetStatus) {
            throw new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_ACCOUNT_STATUS_TRANSITION",
                    "The account is already in the requested status.");
        }

        account.updateStatus(targetStatus);
        String action = targetStatus == AccountStatus.FROZEN ? "ACCOUNT_FROZEN" : "ACCOUNT_UNFROZEN";
        // Ghi nhật ký cùng giao dịch để lỗi ghi nhật ký cũng hoàn tác thay đổi trạng thái.
        audit.recordInCurrentTransaction(new AuditEventCommand(adminUserId, adminRole, action, "ACCOUNT",
                accountId.toString(), AuditOutcome.SUCCESS, requestIp,
                Map.of("reason", reason, "accountNumber", account.getAccountNumber())));
        return summarize(account, ledger.findBalanceByBankAccountId(accountId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public LockedAccount lockAccountForUpdate(Long accountId) {
        return lockedAccount(requireAccountForUpdate(accountId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<LockedAccount> lockAccountsForUpdateInOrder(Long firstId, Long secondId) {
        // Dùng hai truy vấn theo khóa chính để thứ tự lấy khóa không phụ thuộc kế hoạch truy vấn của InnoDB.
        BankAccountEntity lower = requireAccountForUpdate(Math.min(firstId, secondId));
        BankAccountEntity higher = requireAccountForUpdate(Math.max(firstId, secondId));
        return List.of(lockedAccount(lower), lockedAccount(higher));
    }

    @Override
    public Optional<Long> findAccountIdByAccountNumberScalar(String accountNumber) {
        return accounts.findIdByAccountNumber(accountNumber);
    }

    @Override
    public List<Long> findAccountIdsByCustomerId(Long customerId) {
        return accounts.findIdsByCustomerId(customerId);
    }

    private BankAccountEntity requireAccountForUpdate(Long accountId) {
        return accounts.findByIdForUpdate(accountId).orElseThrow(AccountService::accountNotFound);
    }

    private Map<Long, BigDecimal> readBalances(List<BankAccountEntity> accountsToRead) {
        return ledger.findBalancesByBankAccountIds(accountsToRead.stream().map(BankAccountEntity::getId).toList());
    }

    private static AccountSummary summarize(BankAccountEntity account, BigDecimal balance) {
        // Thiếu bản chiếu là lỗi dữ liệu. Không trả số dư bằng không vì có thể che giấu sai lệch sổ cái.
        if (balance == null) {
            throw new IllegalStateException("Customer balance projection is missing for bank account " + account.getId());
        }
        return new AccountSummary(account.getId(), account.getCustomerId(), account.getAccountNumber(),
                account.getCurrency(), account.getStatus().name(), balance.toPlainString(),
                account.getCreatedAt(), account.getUpdatedAt());
    }

    private static LockedAccount lockedAccount(BankAccountEntity account) {
        return new LockedAccount(account.getId(), account.getCustomerId(), account.getAccountNumber(),
                account.getStatus().name(), account.getCurrency());
    }

    private static BapDomainException accountNotFound() {
        return new BapDomainException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "Account not found.");
    }

    private static AccountStatus parseStatusFilter(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return AccountStatus.valueOf(status.strip());
        } catch (IllegalArgumentException exception) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid account status.");
        }
    }

    /** Báo trùng số tài khoản để bên gọi thử lại sau khi giao dịch lỗi đã được hoàn tác. */
    public static class AccountNumberCollisionException extends RuntimeException {

        private AccountNumberCollisionException(DataIntegrityViolationException cause) {
            super(cause);
        }
    }
}
