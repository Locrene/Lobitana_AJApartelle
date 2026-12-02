package edu.cit.lobitana.ajapartelle.expense.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/** An expense recorded by staff (FR-031). Never deleted (NFR-08, database trigger). */
@Entity
@Table(name = "expenses")
public class Expense {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private ExpenseCategory category;

    @Column(name = "client_request_id", length = 36, updatable = false)
    private String clientRequestId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 150)
    private String description;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(name = "receipt_photo_url", length = 500)
    private String receiptPhotoUrl;

    @Column(name = "recorded_by", nullable = false, updatable = false)
    private Long recordedBy;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private OffsetDateTime recordedAt;

    protected Expense() {}

    public Expense(ExpenseCategory category, String clientRequestId, BigDecimal amount, String description,
                   LocalDate expenseDate, Long recordedBy, OffsetDateTime recordedAt) {
        this.category = category;
        this.clientRequestId = clientRequestId;
        this.amount = amount.setScale(2, RoundingMode.UNNECESSARY); // validated: at most 2 decimals
        this.description = description;
        this.expenseDate = expenseDate;
        this.recordedBy = recordedBy;
        this.recordedAt = recordedAt;
    }

    /** The values written to the audit log (NFR-08). */
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("categoryId", category.getId());
        m.put("category", category.getName());
        m.put("amount", amount.toPlainString());
        m.put("description", description);
        m.put("expenseDate", expenseDate.toString());
        m.put("recordedBy", recordedBy);
        m.put("recordedAt", recordedAt.toString());
        return m;
    }

    public Long getId() { return id; }
    public ExpenseCategory getCategory() { return category; }
    public String getClientRequestId() { return clientRequestId; }
    public BigDecimal getAmount() { return amount; }
    public String getDescription() { return description; }
    public LocalDate getExpenseDate() { return expenseDate; }
    public Long getRecordedBy() { return recordedBy; }
    public OffsetDateTime getRecordedAt() { return recordedAt; }
}
