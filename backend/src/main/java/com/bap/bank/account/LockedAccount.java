package com.bap.bank.account;

public record LockedAccount(Long accountId, Long customerId, String accountNumber, String status, String currency) {
}
