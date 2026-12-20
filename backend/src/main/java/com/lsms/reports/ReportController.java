package com.lsms.reports;

import com.lsms.auth.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api")
public class ReportController {
    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    /** Full financial reports: Shop Manager only (FR-002, FR-019). */
    @GetMapping("/reports")
    @PreAuthorize("hasRole('MANAGER')")
    public ReportDtos.Summary summary(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                      @RequestParam(defaultValue = "DAILY") String grouping) {
        return reports.summary(from, to, grouping);
    }

    /** CSV export (FR-020). */
    @GetMapping("/reports/csv")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<byte[]> csv(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                      @RequestParam(defaultValue = "DAILY") String grouping) {
        byte[] body = reports.csv(from, to, grouping).getBytes(StandardCharsets.UTF_8);
        String name = "lsms-report-" + grouping.toLowerCase() + "-" + from + "-to-" + to + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    /** Dashboard for staff. Today's collections are only included for managers. */
    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('MANAGER','ATTENDANT')")
    public ReportDtos.Dashboard dashboard() {
        return reports.dashboard(CurrentUser.get().isManager());
    }
}
