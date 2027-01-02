package com.bap.bank.customer.internal.web;

import com.bap.bank.customer.CustomerSummary;
import com.bap.bank.customer.internal.application.CustomerService;
import com.bap.bank.shared.error.BapDomainException;
import com.bap.bank.shared.web.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminCustomerController {

    private final CustomerService customers;

    public AdminCustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping("/api/v1/admin/customers")
    public PageResponse<CustomerSummary> listCustomers(@RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1) {
            throw new BapDomainException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Page must be non-negative and size must be positive.");
        }
        // Giới hạn số bản ghi mỗi yêu cầu và sắp xếp theo mã duy nhất để thứ tự phân trang ổn định.
        return customers.listCustomers(query, PageRequest.of(page, Math.min(size, 100), Sort.by("id")));
    }
}
