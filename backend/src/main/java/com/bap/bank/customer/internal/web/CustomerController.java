package com.bap.bank.customer.internal.web;

import com.bap.bank.customer.CustomerSummary;
import com.bap.bank.customer.internal.application.CustomerService;
import com.bap.bank.customer.internal.application.CustomerService.UpdateProfileRequest;
import com.bap.bank.identity.AuthenticatedPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers/me")
public class CustomerController {

    private final CustomerService customers;

    public CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    // Cả hai thao tác lấy mã chủ sở hữu từ token đã xác minh trên tuyến API dành cho CUSTOMER.
    @GetMapping
    public CustomerSummary getMyProfile(Authentication authentication) {
        return customers.getMyProfile(AuthenticatedPrincipal.from(authentication).userId());
    }

    @PatchMapping
    public CustomerSummary updateMyProfile(Authentication authentication, @Valid @RequestBody UpdateProfileRequest request) {
        return customers.updateMyProfile(AuthenticatedPrincipal.from(authentication).userId(), request);
    }
}
