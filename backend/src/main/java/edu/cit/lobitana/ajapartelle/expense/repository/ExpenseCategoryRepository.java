package edu.cit.lobitana.ajapartelle.expense.repository;

import edu.cit.lobitana.ajapartelle.expense.entity.ExpenseCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategory, Long> {
    /** Active categories for new entries (FR-031; deactivated ones are hidden, FR-033). */
    List<ExpenseCategory> findByActiveTrueOrderByIdAsc();
}
