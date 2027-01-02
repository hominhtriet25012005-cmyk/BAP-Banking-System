package com.bap.bank.customer.internal.web;

import com.bap.bank.customer.internal.application.CustomerService;
import com.bap.bank.customer.internal.application.CustomerService.RegisterRequest;
import com.bap.bank.customer.internal.application.CustomerService.RegisterResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CustomerRegistrationController {

    private final CustomerService customers;

    public CustomerRegistrationController(CustomerService customers) {
        this.customers = customers;
    }

    // API đăng ký công khai chuyển yêu cầu cho mô-đun Customer vì đăng ký còn cần tạo hồ sơ.
    @PostMapping("/api/v1/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        return customers.register(request);
    }
}
