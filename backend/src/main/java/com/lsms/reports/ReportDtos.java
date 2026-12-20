package com.lsms.reports;

import com.lsms.inventory.InventoryItem;
import com.lsms.orders.Order;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class ReportDtos {
    private ReportDtos() {}

    public record Row(String period, LocalDate start, LocalDate end, int ordersLogged, int completedOrders,
                      BigDecimal paymentsCollected, BigDecimal unpaidBalance) {}

    public record Summary(String grouping, LocalDate from, LocalDate to, List<Row> rows, Row totals,
                          BigDecimal outstandingAllTime, int ordersWithBalance) {}

    public record Dashboard(Map<String, Long> activeByStatus, int activeOrders, int readyForPickup,
                            List<Order> overdue, List<InventoryItem> lowStock, int ordersToday,
                            BigDecimal collectedToday, boolean emailConfigured) {}
}
