package com.bap.bank.ledger.internal.application;

import com.bap.bank.ledger.DepositPostingResult;
import com.bap.bank.ledger.LedgerFacade;
import com.bap.bank.ledger.PostDepositCommand;
import com.bap.bank.ledger.ReconciliationReport;
import com.bap.bank.ledger.internal.domain.BalanceProjectionEntity;
import com.bap.bank.ledger.internal.domain.JournalEntity;
import com.bap.bank.ledger.internal.domain.JournalType;
import com.bap.bank.ledger.internal.domain.LedgerAccountEntity;
import com.bap.bank.ledger.internal.domain.LedgerOwnerType;
import com.bap.bank.ledger.internal.domain.PostingEntity;
import com.bap.bank.ledger.internal.domain.PostingSide;
import com.bap.bank.ledger.internal.infrastructure.BalanceProjectionRepository;
import com.bap.bank.ledger.internal.infrastructure.JournalRepository;
import com.bap.bank.ledger.internal.infrastructure.LedgerAccountRepository;
import com.bap.bank.ledger.internal.infrastructure.PostingRepository;
import com.bap.bank.shared.error.BapDomainException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService implements LedgerFacade {

    private static final String SIMULATED_CASH = "SIMULATED_CASH";
    private static final BigDecimal MAX_POSTED_VND = new BigDecimal("9999999999999999999");

    private final LedgerAccountRepository accounts;
    private final JournalRepository journals;
    private final PostingRepository postings;
    private final BalanceProjectionRepository balances;

    public LedgerService(LedgerAccountRepository accounts, JournalRepository journals, PostingRepository postings,
            BalanceProjectionRepository balances) {
        this.accounts = accounts;
        this.journals = journals;
        this.postings = postings;
        this.balances = balances;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void provisionCustomerAccount(Long bankAccountId) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        LedgerAccountEntity account = accounts.save(new LedgerAccountEntity(bankAccountId, now));
        balances.save(new BalanceProjectionEntity(account.getId(), now));
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal findBalanceByBankAccountId(Long bankAccountId) {
        return balances.findCustomerBalances(List.of(bankAccountId), LedgerOwnerType.CUSTOMER).stream()
                .map(row -> row.getBalance().setScale(0)).findFirst()
                .orElseThrow(() -> missingProjection(bankAccountId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> findBalancesByBankAccountIds(Collection<Long> bankAccountIds) {
        if (bankAccountIds.isEmpty()) {
            return Map.of();
        }
        return balances.findCustomerBalances(bankAccountIds, LedgerOwnerType.CUSTOMER).stream()
                .collect(Collectors.toUnmodifiableMap(BalanceProjectionRepository.AccountBalance::getBankAccountId,
                        row -> row.getBalance().setScale(0)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public DepositPostingResult postDeposit(PostDepositCommand command) {
        BigDecimal amount = requireWholeVnd(command.amount());
        LedgerAccountEntity cash = accounts.findByCode(SIMULATED_CASH)
                .orElseThrow(() -> new IllegalStateException("Simulated cash ledger account is missing."));
        LedgerAccountEntity target = accounts.findByBankAccountIdAndOwnerType(
                command.targetBankAccountId(), LedgerOwnerType.CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("Customer ledger account is missing."));

        // Tiền mô phỏng chỉ được cộng dồn khi đối soát. Khóa bản chiếu của khách để tránh điểm nghẽn chung.
        BalanceProjectionEntity balance = balances.findByLedgerAccountIdForUpdate(target.getId())
                .orElseThrow(() -> missingProjection(command.targetBankAccountId()));
        BigDecimal balanceAfter = balance.getBalance().add(amount).setScale(0);
        if (balanceAfter.compareTo(MAX_POSTED_VND) > 0) {
            throw new BapDomainException(HttpStatus.UNPROCESSABLE_ENTITY, "LIMIT_EXCEEDED",
                    "The resulting balance exceeds the supported VND range.");
        }

        Instant postedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        JournalEntity journal = new JournalEntity(command.businessTxId(), JournalType.DEPOSIT,
                command.description(), postedAt);
        List<PostingEntity> lines = List.of(
                new PostingEntity(journal, cash.getId(), 1, PostingSide.DEBIT, amount, postedAt),
                new PostingEntity(journal, target.getId(), 2, PostingSide.CREDIT, amount, postedAt));
        journal.requireBalanced(lines);
        journals.save(journal);
        postings.saveAll(lines);
        balance.updateBalance(balanceAfter, postedAt);
        return new DepositPostingResult(journal.getId(), balanceAfter);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public ReconciliationReport reconcileAllBalances() {
        // Dùng một ảnh chụp dữ liệu đã xác nhận cho cả hai truy vấn để giao dịch đồng thời không gây lệch giả.
        List<String> discrepancies = new ArrayList<>();
        for (Long journalId : journals.findUnbalancedJournalIds()) {
            discrepancies.add("Journal " + journalId + " is unbalanced or has fewer than two postings.");
        }

        BigDecimal simulatedCashBalance = BigDecimal.ZERO;
        BigDecimal totalCustomerBalances = BigDecimal.ZERO;
        boolean cashFound = false;
        for (PostingRepository.ReconciliationBalance row : postings.findReconciliationBalances()) {
            BigDecimal netCredits = row.getNetCredits().setScale(0);
            if (SIMULATED_CASH.equals(row.getCode())) {
                // Số dư tài sản tăng theo bên Nợ, ngược chiều số dư tiền gửi của khách.
                simulatedCashBalance = netCredits.negate();
                cashFound = true;
                continue;
            }
            BigDecimal projected = row.getProjectionBalance();
            if (projected == null) {
                discrepancies.add("Missing balance projection for ledger account " + row.getLedgerAccountId() + ".");
                continue;
            }
            totalCustomerBalances = totalCustomerBalances.add(projected.setScale(0));
            if (projected.compareTo(netCredits) != 0) {
                discrepancies.add("Ledger account " + row.getLedgerAccountId() + " projects " + projected
                        + " VND but postings total " + netCredits + " VND.");
            }
        }

        if (!cashFound) {
            discrepancies.add("Simulated cash ledger account is missing.");
        }
        if (simulatedCashBalance.compareTo(totalCustomerBalances) != 0) {
            discrepancies.add("Simulated cash balance differs from total customer projections.");
        }
        return new ReconciliationReport(discrepancies.isEmpty(), simulatedCashBalance, totalCustomerBalances,
                discrepancies);
    }

    private static BigDecimal requireWholeVnd(BigDecimal amount) {
        // Chỉ chuẩn hóa về số nguyên khi giá trị giữ nguyên và vừa với cột DECIMAL(19,0).
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX_POSTED_VND) > 0
                || amount.stripTrailingZeros().scale() > 0) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Amount must be a positive whole VND value within the supported range.");
        }
        return amount.setScale(0);
    }

    private static IllegalStateException missingProjection(Long bankAccountId) {
        return new IllegalStateException("Customer balance projection is missing for bank account " + bankAccountId);
    }
}
