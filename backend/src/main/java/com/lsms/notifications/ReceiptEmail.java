package com.lsms.notifications;

/** Everything needed to email a claim receipt. Built by the orders module, so notifications never reads orders. */
public record ReceiptEmail(String orderId, String trackingCode, String customerName, String customerEmail,
                           String itemsText, String total, String paid, String balance, String dueAt, String status) {}
