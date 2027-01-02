package com.bap.bank.ledger;

public record PostReversalCommand(Long reversalBusinessTxId, Long originalBusinessTxId, String description) {
}
