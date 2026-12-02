package edu.cit.lobitana.ajapartelle.expense.repository;

import edu.cit.lobitana.ajapartelle.expense.entity.Expense;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    /** Expenses of one date with category and the name of whoever recorded them, newest first (FR-032). */
    @Query("""
            select e, u.fullName from Expense e join fetch e.category, edu.cit.lobitana.ajapartelle.user.entity.User u
            where u.id = e.recordedBy and e.expenseDate = :date order by e.recordedAt desc, e.id desc""")
    List<Object[]> findOnDateWithRecorder(LocalDate date);

    @Query("select coalesce(sum(e.amount), 0) from Expense e where e.expenseDate = :date")
    BigDecimal sumOn(LocalDate date);

    Optional<Expense> findByClientRequestId(String clientRequestId);
}
