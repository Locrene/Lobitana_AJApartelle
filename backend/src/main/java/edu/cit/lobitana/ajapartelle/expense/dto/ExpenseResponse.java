package edu.cit.lobitana.ajapartelle.expense.dto;

import edu.cit.lobitana.ajapartelle.expense.entity.Expense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record ExpenseResponse(Long id, Long categoryId, String category, BigDecimal amount, String description,
                              LocalDate expenseDate, Long recordedBy, String recordedByName, OffsetDateTime recordedAt) {
    public static ExpenseResponse from(Expense e, String recordedByName) {
        return new ExpenseResponse(e.getId(), e.getCategory().getId(), e.getCategory().getName(), e.getAmount(),
                e.getDescription(), e.getExpenseDate(), e.getRecordedBy(), recordedByName, e.getRecordedAt());
    }

    /** The expenses of one date and their total (FR-032). */
    public record DayList(LocalDate date, int count, BigDecimal total, List<ExpenseResponse> items) {}

    public record Category(Long id, String name) {}
}
