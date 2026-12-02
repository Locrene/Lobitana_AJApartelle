package edu.cit.lobitana.ajapartelle.expense.service;

import edu.cit.lobitana.ajapartelle.audit.service.AuditService;
import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.expense.dto.ExpenseResponse;
import edu.cit.lobitana.ajapartelle.expense.dto.RecordExpenseRequest;
import edu.cit.lobitana.ajapartelle.expense.entity.Expense;
import edu.cit.lobitana.ajapartelle.expense.entity.ExpenseCategory;
import edu.cit.lobitana.ajapartelle.expense.repository.ExpenseCategoryRepository;
import edu.cit.lobitana.ajapartelle.expense.repository.ExpenseRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Expense recording (FR-031) and the day's list and total (FR-032). Every create is audited (NFR-08); expenses
 * are never deleted (database trigger). A repeated clientRequestId returns the expense already saved.
 */
@Service
public class ExpenseService {
    private final ExpenseRepository expenses;
    private final ExpenseCategoryRepository categories;
    private final AuditService audit;
    private final Clock clock;

    public ExpenseService(ExpenseRepository expenses, ExpenseCategoryRepository categories, AuditService audit,
                          Clock clock) {
        this.expenses = expenses;
        this.categories = categories;
        this.audit = audit;
        this.clock = clock;
    }

    public record Recorded(Expense expense, boolean created) {}

    @Transactional(readOnly = true)
    public List<ExpenseResponse.Category> activeCategories() {
        return categories.findByActiveTrueOrderByIdAsc().stream()
                .map(c -> new ExpenseResponse.Category(c.getId(), c.getName())).toList();
    }

    @Transactional
    public Recorded record(Long staffId, RecordExpenseRequest req) {
        if (req.clientRequestId() != null) {
            var earlier = expenses.findByClientRequestId(req.clientRequestId());
            if (earlier.isPresent()) return new Recorded(earlier.get(), false);
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate date = req.expenseDate() == null ? today : req.expenseDate();
        if (date.isAfter(today)) {
            throw ApiException.invalidField("expenseDate", "The expense date cannot be in the future.");
        }
        ExpenseCategory category = categories.findById(req.categoryId())
                .filter(ExpenseCategory::isActive)
                .orElseThrow(() -> ApiException.invalidField("categoryId", "Choose one of the listed categories."));
        Expense e = expenses.saveAndFlush(new Expense(category, req.clientRequestId(), req.amount(), req.description(),
                date, staffId, OffsetDateTime.now(clock)));
        audit.record(AuditService.EXPENSE, e.getId(), "CREATE", staffId, null, e.auditSnapshot());
        return new Recorded(e, true);
    }

    /** The expenses of one date (default today) and their total; every staff member's entries (Q9). */
    @Transactional(readOnly = true)
    public ExpenseResponse.DayList listOn(LocalDate date) {
        LocalDate day = date == null ? LocalDate.now(clock) : date;
        List<ExpenseResponse> items = expenses.findOnDateWithRecorder(day).stream()
                .map(row -> ExpenseResponse.from((Expense) row[0], (String) row[1])).toList();
        BigDecimal total = items.stream().map(ExpenseResponse::amount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return new ExpenseResponse.DayList(day, items.size(), total, items);
    }

    @Transactional(readOnly = true)
    public ExpenseResponse view(Expense e) {
        return expenses.findOnDateWithRecorder(e.getExpenseDate()).stream()
                .filter(row -> ((Expense) row[0]).getId().equals(e.getId()))
                .map(row -> ExpenseResponse.from((Expense) row[0], (String) row[1]))
                .findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Expense not found."));
    }

    /** Today's expenses for the owner dashboard (FR-035). */
    @Transactional(readOnly = true)
    public BigDecimal totalOn(LocalDate day) {
        return expenses.sumOn(day).setScale(2, RoundingMode.HALF_UP);
    }
}
