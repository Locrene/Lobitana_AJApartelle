package edu.cit.lobitana.ajapartelle.expense.controller;

import edu.cit.lobitana.ajapartelle.auth.security.AuthUser;
import edu.cit.lobitana.ajapartelle.expense.dto.ExpenseResponse;
import edu.cit.lobitana.ajapartelle.expense.dto.RecordExpenseRequest;
import edu.cit.lobitana.ajapartelle.expense.service.ExpenseService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Expenses (Appendix E: POST, GET /expenses; Appendix F: staff and owner record expenses).
 * Roles are checked by URL rules in SecurityConfig and by @PreAuthorize (FR-044).
 */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('STAFF','OWNER')")
@Tag(name = "Expenses", description = "Daily expenses recorded by staff, by category")
public class ExpenseController {
    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @GetMapping("/expense-categories")
    @Operation(summary = "Active expense categories for new entries (FR-031)")
    public List<ExpenseResponse.Category> categories() {
        return expenseService.activeCategories();
    }

    @PostMapping("/expenses")
    @Operation(summary = "Record an expense; date defaults to today, never in the future (FR-031). 201 when saved, "
            + "200 when the same clientRequestId was already saved")
    public ResponseEntity<ExpenseResponse> record(@AuthenticationPrincipal AuthUser me,
                                                  @Valid @RequestBody RecordExpenseRequest req) {
        ExpenseService.Recorded r = expenseService.record(me.id(), req);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(expenseService.view(r.expense()));
    }

    @GetMapping("/expenses")
    @Operation(summary = "Expenses of one date (default today) and their total (FR-032)")
    public ExpenseResponse.DayList list(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return expenseService.listOn(date);
    }
}
