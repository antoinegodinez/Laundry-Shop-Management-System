package com.lsms.customers;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Customer profiles (FR-004, FR-005). Attendants and managers. */
@RestController
@RequestMapping("/api/customers")
@PreAuthorize("hasAnyRole('MANAGER','ATTENDANT')")
public class CustomerController {
    private final CustomerService customers;

    public CustomerController(CustomerService customers) {
        this.customers = customers;
    }

    @GetMapping
    public List<Customer> search(@RequestParam(required = false) String q) {
        return customers.search(q);
    }

    @GetMapping("/{id}")
    public Customer get(@PathVariable String id) {
        return customers.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Customer create(@Valid @RequestBody CustomerRequest req) {
        return customers.create(req);
    }

    @PutMapping("/{id}")
    public Customer update(@PathVariable String id, @Valid @RequestBody CustomerRequest req) {
        return customers.update(id, req);
    }
}
