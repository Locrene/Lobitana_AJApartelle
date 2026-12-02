package edu.cit.lobitana.ajapartelle.expense.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/** An expense (FR-031): category, amount above zero, short description, and a date that defaults to today. */
public record RecordExpenseRequest(
        @NotNull(message = "Choose a category")
        Long categoryId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be more than zero")
        @Digits(integer = 8, fraction = 2, message = "Amount can have at most 2 decimal places")
        BigDecimal amount,

        @NotBlank(message = "Describe the expense")
        @Size(max = 150, message = "Description must be at most 150 characters")
        String description,

        /** Omitted: today (Asia/Manila). Never in the future (Q9). */
        LocalDate expenseDate,

        @Size(max = 36, message = "Request id is too long")
        String clientRequestId
) {
    public RecordExpenseRequest {
        if (description != null) description = description.trim();
        if (clientRequestId != null && clientRequestId.isBlank()) clientRequestId = null;
    }
}
