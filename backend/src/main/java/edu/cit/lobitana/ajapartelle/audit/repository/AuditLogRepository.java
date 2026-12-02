package edu.cit.lobitana.ajapartelle.audit.repository;

import edu.cit.lobitana.ajapartelle.audit.entity.AuditLog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByEntityAndEntityIdOrderByIdAsc(String entity, Long entityId);

    /** Activity log (FR-038): entries in [from, to), newest first, with the name and role of who made them. */
    @Query(value = """
            select a, u.fullName, u.role from AuditLog a
            left join edu.cit.lobitana.ajapartelle.user.entity.User u on u.id = a.changedBy
            where a.changedAt >= :from and a.changedAt < :to
            order by a.changedAt desc, a.id desc""",
            countQuery = "select count(a) from AuditLog a where a.changedAt >= :from and a.changedAt < :to")
    Page<Object[]> findBetween(OffsetDateTime from, OffsetDateTime to, Pageable page);

    /** The same, for one user only. */
    @Query(value = """
            select a, u.fullName, u.role from AuditLog a
            left join edu.cit.lobitana.ajapartelle.user.entity.User u on u.id = a.changedBy
            where a.changedAt >= :from and a.changedAt < :to and a.changedBy = :userId
            order by a.changedAt desc, a.id desc""",
            countQuery = """
            select count(a) from AuditLog a
            where a.changedAt >= :from and a.changedAt < :to and a.changedBy = :userId""")
    Page<Object[]> findBetweenByUser(OffsetDateTime from, OffsetDateTime to, Long userId, Pageable page);
}
