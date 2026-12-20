package com.lsms.orders;

import com.lsms.auth.CurrentUser;
import com.lsms.notifications.EmailResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Order intake, workflow, payments and receipts. Attendants and managers (FR-002). */
@RestController
@RequestMapping("/api/orders")
@PreAuthorize("hasAnyRole('MANAGER','ATTENDANT')")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    /** Core feature: create an order, optionally take a down payment and email the claim receipt. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDtos.OrderCreated create(@Valid @RequestBody OrderDtos.CreateOrderRequest req) {
        return orders.create(req, CurrentUser.get());
    }

    @GetMapping
    public List<Order> search(@RequestParam(required = false) String q,
                              @RequestParam(required = false) String status,
                              @RequestParam(defaultValue = "false") boolean overdue) {
        return orders.search(q, status, overdue);
    }

    @GetMapping("/{id}")
    public OrderDtos.OrderDetail detail(@PathVariable String id) {
        return orders.detail(id);
    }

    @PostMapping("/{id}/advance")
    public Order advance(@PathVariable String id, @Valid @RequestBody(required = false) OrderDtos.AdvanceRequest req) {
        return orders.advance(id, req == null ? null : req.overrideNote(), CurrentUser.get());
    }

    @PostMapping("/{id}/payments")
    public Order pay(@PathVariable String id, @Valid @RequestBody OrderDtos.PaymentRequest req) {
        return orders.recordPayment(id, req, CurrentUser.get());
    }

    @PostMapping("/{id}/email-receipt")
    public EmailResult emailReceipt(@PathVariable String id) {
        return orders.emailReceipt(id);
    }
}
