package edu.cit.lobitana.ajapartelle.report.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Monthly summary for the owner (FR-036). Definitions (Increment 3 decision):
 * bookings by status and source = bookings whose check-in date is in the month; nights sold = nights inside the
 * month (clipped at the month edges) of CONFIRMED, CHECKED_IN and CHECKED_OUT bookings; occupancy % = nights sold ÷
 * (active rooms × days in month); income by method = non-voided payments received in the month (Asia/Manila);
 * expenses by category = expense date in the month; net income = income − expenses.
 */
public record MonthlyReport(
        String month,
        LocalDate firstDay,
        LocalDate lastDay,
        int daysInMonth,
        long activeRooms,
        long bookingsTotal,
        Map<String, Long> bookingsByStatus,
        Map<String, Long> bookingsBySource,
        long nightsSold,
        BigDecimal occupancyRate,
        Map<String, BigDecimal> incomeByMethod,
        BigDecimal totalIncome,
        List<CategoryTotal> expensesByCategory,
        BigDecimal totalExpenses,
        BigDecimal netIncome,
        OffsetDateTime generatedAt
) {
    public record CategoryTotal(Long categoryId, String category, BigDecimal total) {}
}
