package com.bap.bank.transaction.internal.web;

import com.bap.bank.identity.AuthenticatedPrincipal;
import com.bap.bank.transaction.internal.application.DepositResponse;
import com.bap.bank.transaction.internal.application.DepositService;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/transactions")
public class AdminDepositController {

    private final DepositService deposits;

    public AdminDepositController(DepositService deposits) {
        this.deposits = deposits;
    }

    @PostMapping("/deposits")
    @ResponseStatus(HttpStatus.CREATED)
    public DepositResponse deposit(Authentication authentication, HttpServletRequest servletRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        AuthenticatedPrincipal admin = AuthenticatedPrincipal.from(authentication);
        return deposits.deposit(admin, servletRequest.getRemoteAddr(), request.targetAccountId(),
                request.amount(), request.description(), idempotencyKey);
    }

    public record DepositRequest(@NotNull Long targetAccountId,
            @NotBlank @JsonDeserialize(using = AmountStringDeserializer.class) String amount,
            @Size(max = 255) String description) {
    }

    static final class AmountStringDeserializer extends StdScalarDeserializer<String> {

        AmountStringDeserializer() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            // Chỉ nhận token chuỗi để Jackson không tự đổi số JSON thành chuỗi tiền hợp lệ.
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Amount must be a JSON string.");
            }
            return parser.getText();
        }
    }
}
