package com.bap.bank.transaction.internal.web;

import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.transaction.internal.application.TransferResponse;
import com.bap.bank.transaction.internal.application.TransferService;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransferController {

    private final TransferService transfers;

    public TransferController(TransferService transfers) {
        this.transfers = transfers;
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    public TransferResponse transfer(Authentication authentication, HttpServletRequest servletRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        AuthenticatedPrincipal caller = AuthenticatedPrincipal.from(authentication);
        return transfers.transfer(caller, servletRequest.getRemoteAddr(), request.sourceAccountId(),
                request.targetAccountNumber(), request.amount(), request.description(), idempotencyKey);
    }

    public record TransferRequest(@NotNull Long sourceAccountId, @NotBlank String targetAccountNumber,
            @NotBlank @JsonDeserialize(using = AdminDepositController.AmountStringDeserializer.class) String amount,
            @Size(max = 255) String description) {
    }
}
