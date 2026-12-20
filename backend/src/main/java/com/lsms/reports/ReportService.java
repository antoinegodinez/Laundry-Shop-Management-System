package com.lsms.reports;

import com.lsms.common.AppException;
import com.lsms.inventory.InventoryService;
import com.lsms.notifications.NotificationService;
import com.lsms.orders.Order;
import com.lsms.orders.OrderService;
import com.lsms.orders.OrderStatus;
import com.lsms.payments.Payment;
import com.lsms.payments.PaymentService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * Reports module (read-only): daily, weekly and monthly summaries (FR-019), CSV export (FR-020)
 * and the dashboard. It reads other modules' data only through their services.
 */
@Service
public class ReportService {
    private final OrderService orders;
    private final PaymentService payments;
    private final InventoryService inventory;
    private final NotificationService notifications;
    private final ZoneId zone;

    public ReportService(OrderService orders, PaymentService payments, InventoryService inventory,
                         NotificationService notifications, @Value("${lsms.timezone}") String timezone) {
        this.orders = orders;
        this.payments = payments;
        this.inventory = inventory;
        this.notifications = notifications;
        this.zone = ZoneId.of(timezone);
    }

    public ReportDtos.Summary summary(LocalDate from, LocalDate to, String grouping) {
        if (from == null || to == null) throw AppException.badRequest("Choose a start and end date.");
        if (to.isBefore(from)) throw AppException.field("to", "End date must be on or after the start date.");
        if (ChronoUnit.DAYS.between(from, to) > 366) throw AppException.field("to", "Choose a range of at most 12 months.");
        String g = grouping == null ? "DAILY" : grouping.toUpperCase();
        if (!Set.of("DAILY", "WEEKLY", "MONTHLY").contains(g)) throw AppException.field("grouping", "Grouping must be DAILY, WEEKLY or MONTHLY.");

        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        List<Order> all = orders.all();
        List<Payment> pays = payments.between(start, end);

        List<ReportDtos.Row> rows = new ArrayList<>();
        LocalDate cursor = bucketStart(from, g);
        while (!cursor.isAfter(to)) {
            LocalDate bEnd = bucketEnd(cursor, g);
            LocalDate s = cursor.isBefore(from) ? from : cursor;
            LocalDate e = bEnd.isAfter(to) ? to : bEnd;
            rows.add(row(label(cursor, g), s, e, all, pays));
            cursor = bEnd.plusDays(1);
        }
        ReportDtos.Row totals = row("TOTAL", from, to, all, pays);
        BigDecimal outstanding = all.stream().map(Order::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        int withBalance = (int) all.stream().filter(o -> o.balance().signum() > 0).count();
        return new ReportDtos.Summary(g, from, to, rows, totals, outstanding, withBalance);
    }

    private ReportDtos.Row row(String label, LocalDate s, LocalDate e, List<Order> all, List<Payment> pays) {
        Instant a = s.atStartOfDay(zone).toInstant();
        Instant b = e.plusDays(1).atStartOfDay(zone).toInstant();
        List<Order> logged = all.stream().filter(o -> in(o.receivedAt(), a, b)).toList();
        int completed = (int) all.stream().filter(o -> OrderStatus.CLAIMED.equals(o.status()) && in(o.claimedAt(), a, b)).count();
        BigDecimal collected = pays.stream().filter(p -> in(p.paidAt(), a, b)).map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal unpaid = logged.stream().map(Order::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ReportDtos.Row(label, s, e, logged.size(), completed, collected, unpaid);
    }

    private static boolean in(Instant t, Instant a, Instant b) {
        return t != null && !t.isBefore(a) && t.isBefore(b);
    }

    private static LocalDate bucketStart(LocalDate d, String g) {
        return switch (g) {
            case "WEEKLY" -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "MONTHLY" -> d.withDayOfMonth(1);
            default -> d;
        };
    }

    private static LocalDate bucketEnd(LocalDate start, String g) {
        return switch (g) {
            case "WEEKLY" -> start.plusDays(6);
            case "MONTHLY" -> start.with(TemporalAdjusters.lastDayOfMonth());
            default -> start;
        };
    }

    private static String label(LocalDate start, String g) {
        return switch (g) {
            case "WEEKLY" -> "Week of " + start;
            case "MONTHLY" -> start.format(DateTimeFormatter.ofPattern("MMMM yyyy"));
            default -> start.toString();
        };
    }

    public String csv(LocalDate from, LocalDate to, String grouping) {
        ReportDtos.Summary s = summary(from, to, grouping);
        StringBuilder sb = new StringBuilder("Period,Start,End,Orders Logged,Completed Orders,Payments Collected (PHP),Unpaid Balance (PHP)\n");
        for (ReportDtos.Row r : s.rows()) append(sb, r);
        append(sb, s.totals());
        return sb.toString();
    }

    private static void append(StringBuilder sb, ReportDtos.Row r) {
        sb.append('"').append(r.period().replace("\"", "\"\"")).append('"').append(',')
                .append(r.start()).append(',').append(r.end()).append(',')
                .append(r.ordersLogged()).append(',').append(r.completedOrders()).append(',')
                .append(r.paymentsCollected()).append(',').append(r.unpaidBalance()).append('\n');
    }

    public ReportDtos.Dashboard dashboard(boolean includeMoney) {
        List<Order> all = orders.all();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String stage : OrderStatus.STAGES) {
            if (!OrderStatus.CLAIMED.equals(stage)) byStatus.put(stage, 0L);
        }
        all.stream().filter(o -> !OrderStatus.CLAIMED.equals(o.status()))
                .forEach(o -> byStatus.merge(o.status(), 1L, Long::sum));
        int active = (int) all.stream().filter(o -> !OrderStatus.CLAIMED.equals(o.status())).count();
        List<Order> overdue = all.stream().filter(Order::overdue)
                .sorted(Comparator.comparing(Order::dueAt)).limit(10).toList();
        Instant todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant();
        Instant tomorrow = todayStart.plus(1, ChronoUnit.DAYS);
        int today = (int) all.stream().filter(o -> in(o.receivedAt(), todayStart, tomorrow)).count();
        BigDecimal collected = includeMoney
                ? payments.between(todayStart, tomorrow).stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                : null;
        return new ReportDtos.Dashboard(byStatus, active, byStatus.getOrDefault(OrderStatus.READY, 0L).intValue(),
                overdue, inventory.lowStock(), today, collected, notifications.isConfigured());
    }
}
