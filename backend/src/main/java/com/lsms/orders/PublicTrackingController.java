package com.lsms.orders;

import com.lsms.auth.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Customer-facing endpoints: public tracking (FR-021) and "My orders" after Google sign-in. */
@RestController
public class PublicTrackingController {
    private final OrderService orders;

    public PublicTrackingController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/api/public/track")
    public OrderDtos.PublicTracking track(@RequestParam String code, @RequestParam String phone) {
        return orders.track(code, phone);
    }

    /** A customer only ever sees their own orders: the customer ID comes from the verified token, not the request. */
    @GetMapping("/api/my/orders")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<Order> myOrders() {
        return orders.forCustomer(CurrentUser.get().id());
    }
}
