package edu.cit.lobitana.ajapartelle.report.service;

import edu.cit.lobitana.ajapartelle.booking.entity.BookingSource;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;
import edu.cit.lobitana.ajapartelle.payment.entity.PaymentMethod;
import edu.cit.lobitana.ajapartelle.report.dto.MonthlyReport;
import edu.cit.lobitana.ajapartelle.report.repository.ReportRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Monthly summary of bookings, nights, occupancy, income and expenses (FR-036). Definitions: see MonthlyReport. */
@Service
public class ReportService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final ReportRepository reports;
    private final Clock clock;
    private final ZoneId zone;

    public ReportService(ReportRepository reports, Clock clock, ZoneId businessZone) {
        this.reports = reports;
        this.clock = clock;
        this.zone = businessZone;
    }

    /** All figures are read in one REPEATABLE READ transaction (one database snapshot), so they describe the same moment. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MonthlyReport monthly(YearMonth month) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.plusMonths(1).atDay(1);
        int days = month.lengthOfMonth();

        Map<String, Long> byStatus = zeroCounts(BookingStatus.values());
        reports.bookingsCheckingInBy("status", from, to).forEach(byStatus::put);
        Map<String, Long> bySource = zeroCounts(BookingSource.values());
        reports.bookingsCheckingInBy("source", from, to).forEach(bySource::put);
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();

        long nights = reports.nightsSold(from, to);
        long rooms = reports.activeRooms();
        BigDecimal occupancy = rooms == 0 ? BigDecimal.ZERO.setScale(1)
                : BigDecimal.valueOf(nights * 100L).divide(BigDecimal.valueOf(rooms * days), 1, RoundingMode.HALF_UP);

        Map<String, BigDecimal> income = new LinkedHashMap<>();
        for (PaymentMethod m : PaymentMethod.values()) income.put(m.name(), ZERO);
        reports.incomeByMethod(from.atStartOfDay(zone).toOffsetDateTime(), to.atStartOfDay(zone).toOffsetDateTime())
                .forEach((method, sum) -> income.put(method, scale(sum)));
        BigDecimal totalIncome = income.values().stream().reduce(ZERO, BigDecimal::add);

        List<MonthlyReport.CategoryTotal> expenses = reports.expensesByCategory(from, to).stream()
                .map(c -> new MonthlyReport.CategoryTotal(c.categoryId(), c.category(), scale(c.total()))).toList();
        BigDecimal totalExpenses = expenses.stream().map(MonthlyReport.CategoryTotal::total).reduce(ZERO, BigDecimal::add);

        return new MonthlyReport(month.toString(), from, to.minusDays(1), days, rooms, total, byStatus, bySource,
                nights, occupancy, income, totalIncome, expenses, totalExpenses, totalIncome.subtract(totalExpenses),
                OffsetDateTime.now(clock));
    }

    private static Map<String, Long> zeroCounts(Enum<?>[] values) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (Enum<?> v : values) m.put(v.name(), 0L);
        return m;
    }

    private static BigDecimal scale(BigDecimal amount) {
        return amount == null ? ZERO : amount.setScale(2, RoundingMode.HALF_UP);
    }
}
