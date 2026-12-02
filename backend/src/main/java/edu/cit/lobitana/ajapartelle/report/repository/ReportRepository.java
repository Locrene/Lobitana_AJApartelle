package edu.cit.lobitana.ajapartelle.report.repository;

import edu.cit.lobitana.ajapartelle.report.dto.MonthlyReport;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only figures for the monthly summary (FR-036), computed by the database in one query each.
 * Date ranges are half-open: [from, to).
 */
@Repository
public class ReportRepository {
    private final JdbcTemplate jdbc;

    public ReportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Bookings whose check-in date falls in [from, to), counted per value of the given column (status or source). */
    public Map<String, Long> bookingsCheckingInBy(String column, LocalDate from, LocalDate to) {
        if (!column.equals("status") && !column.equals("source")) throw new IllegalArgumentException(column);
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("SELECT " + column + ", COUNT(*) FROM bookings WHERE check_in_date >= ?::date AND check_in_date < ?::date GROUP BY "
                + column, rs -> { counts.put(rs.getString(1), rs.getLong(2)); }, from, to);
        return counts;
    }

    /** Nights of CONFIRMED, CHECKED_IN and CHECKED_OUT stays that fall inside [from, to), clipped at both edges. */
    public long nightsSold(LocalDate from, LocalDate to) {
        Long nights = jdbc.queryForObject("""
                SELECT COALESCE(SUM(LEAST(check_out_date, ?::date) - GREATEST(check_in_date, ?::date)), 0)
                FROM bookings
                WHERE status IN ('CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT')
                  AND check_in_date < ?::date AND check_out_date > ?::date""", Long.class, to, from, to, from);
        return nights == null ? 0 : nights;
    }

    public long activeRooms() {
        Long n = jdbc.queryForObject("SELECT COUNT(*) FROM rooms WHERE active", Long.class);
        return n == null ? 0 : n;
    }

    /** Non-voided payments received in [from, to), per method. */
    public Map<String, BigDecimal> incomeByMethod(OffsetDateTime from, OffsetDateTime to) {
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        jdbc.query("""
                SELECT method, SUM(amount) FROM payments
                WHERE voided_at IS NULL AND received_at >= ? AND received_at < ? GROUP BY method""",
                rs -> { sums.put(rs.getString(1), rs.getBigDecimal(2)); }, from, to);
        return sums;
    }

    /** Expenses dated in [from, to), per category, in category order. */
    public List<MonthlyReport.CategoryTotal> expensesByCategory(LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT c.id, c.name, SUM(e.amount) FROM expenses e JOIN expense_categories c ON c.id = e.category_id
                WHERE e.expense_date >= ?::date AND e.expense_date < ?::date
                GROUP BY c.id, c.name ORDER BY c.id""",
                (rs, i) -> new MonthlyReport.CategoryTotal(rs.getLong(1), rs.getString(2), rs.getBigDecimal(3)), from, to);
    }
}
