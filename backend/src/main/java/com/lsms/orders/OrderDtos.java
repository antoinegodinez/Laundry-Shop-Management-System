package com.lsms.orders;

import com.lsms.notifications.EmailResult;
import com.lsms.notifications.NotificationService;
import com.lsms.payments.Payment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {
    private OrderDtos() {}

    public record ItemRequest(
            @NotBlank(message = "Choose a service.") String serviceId,
            @NotNull(message = "Enter a quantity.") @DecimalMin(value = "0.1", message = "Quantity must be at least 0.1.")
            @DecimalMax(value = "500", message = "Quantity is too large.") Double quantity) {}

    public record CreateOrderRequest(
            @NotBlank(message = "Choose a customer.") String customerId,
            @NotEmpty(message = "Add at least one service.") @Size(max = 10, message = "At most 10 services per order.")
            List<@Valid ItemRequest> items,
            @Size(max = 500, message = "Special instructions are too long.") String specialNotes,
            @DecimalMin(value = "0", message = "Payment cannot be negative.")
            @Digits(integer = 7, fraction = 2, message = "Use at most 2 decimal places.") BigDecimal initialPayment,
            String paymentMethod,
            boolean sendEmail) {}

    public record PaymentRequest(
            @NotNull(message = "Enter an amount.") @DecimalMin(value = "0.01", message = "Amount must be greater than 0.")
            @Digits(integer = 7, fraction = 2, message = "Use at most 2 decimal places.") BigDecimal amount,
            @NotBlank(message = "Choose a payment method.") String method) {}

    public record AdvanceRequest(@Size(max = 300, message = "Override note is too long.") String overrideNote) {}

    public record StatusLogEntry(String fromStatus, String toStatus, String changedByName, String note, Instant changedAt) {}

    public record OrderDetail(Order order, List<StatusLogEntry> statusLog, List<Payment> payments,
                              List<NotificationService.EmailLog> emails) {}

    /** Response of order creation: the order plus what happened to the receipt email. */
    public record OrderCreated(Order order, EmailResult email) {}

    public record PublicTracking(String trackingCode, String customerFirstName, String status, List<String> stages,
                                 Instant receivedAt, Instant dueAt, Instant claimedAt, BigDecimal balance) {}
}
