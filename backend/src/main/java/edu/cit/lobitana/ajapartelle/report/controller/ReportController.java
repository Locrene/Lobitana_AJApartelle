package edu.cit.lobitana.ajapartelle.report.controller;

import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.report.dto.MonthlyReport;
import edu.cit.lobitana.ajapartelle.report.service.ReportService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** Owner reports (Appendix E: GET /owner/reports/monthly; Appendix F: owner only, by the /owner/** URL rule too). */
@RestController
@RequestMapping("/api/v1/owner/reports")
@PreAuthorize("hasRole('OWNER')")
@Tag(name = "Owner reports", description = "Monthly summary of bookings, occupancy, income and expenses")
public class ReportController {
    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/monthly")
    @Operation(summary = "Monthly summary for month=YYYY-MM (FR-036)")
    public MonthlyReport monthly(@RequestParam String month) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw ApiException.invalidField("month", "Choose a month in the format YYYY-MM, for example 2026-11.");
        }
        if (ym.getYear() < 2000 || ym.getYear() > 2100) {
            throw ApiException.invalidField("month", "Choose a month between the years 2000 and 2100.");
        }
        return reportService.monthly(ym);
    }
}
