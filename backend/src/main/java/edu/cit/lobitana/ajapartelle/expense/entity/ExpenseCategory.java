package edu.cit.lobitana.ajapartelle.expense.entity;

import jakarta.persistence.*;

/** Expense category (FR-031). Seeded by migration V5; owner management (FR-033) comes later. */
@Entity
@Table(name = "expense_categories")
public class ExpenseCategory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private boolean active = true;

    protected ExpenseCategory() {}

    public Long getId() { return id; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
}
