package edu.cit.lobitana.ajapartelle.audit.service;

import edu.cit.lobitana.ajapartelle.audit.dto.AuditPage;
import edu.cit.lobitana.ajapartelle.audit.entity.AuditLog;
import edu.cit.lobitana.ajapartelle.audit.repository.AuditLogRepository;
import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.user.entity.Role;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * Activity log for the owner (FR-038): every create and update of bookings, payments and expenses, with who made it,
 * when, and the old and new values; filterable by date range (Asia/Manila dates, both ends included) and user.
 */
@Service
public class AuditQueryService {
    public static final int MAX_PAGE_SIZE = 200;
    private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);
    private static final LocalDate LATEST = LocalDate.of(2100, 12, 31);

    private final AuditLogRepository auditLogs;
    private final ZoneId zone;

    public AuditQueryService(AuditLogRepository auditLogs, ZoneId businessZone) {
        this.auditLogs = auditLogs;
        this.zone = businessZone;
    }

    @Transactional(readOnly = true)
    public AuditPage search(LocalDate from, LocalDate to, Long userId, int page, int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw ApiException.invalidField("size", "Page size must be 1 to " + MAX_PAGE_SIZE + ".");
        }
        if (page < 0) throw ApiException.invalidField("page", "Page must be 0 or more.");
        if (from != null && to != null && to.isBefore(from)) {
            throw ApiException.invalidField("INVALID_DATES", "to", "The end date must be on or after the start date.");
        }
        OffsetDateTime start = (from == null ? EARLIEST : from).atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime end = (to == null ? LATEST : to).plusDays(1).atStartOfDay(zone).toOffsetDateTime();
        PageRequest pageable = PageRequest.of(page, size);
        Page<Object[]> rows = userId == null
                ? auditLogs.findBetween(start, end, pageable)
                : auditLogs.findBetweenByUser(start, end, userId, pageable);
        return new AuditPage(from, to, userId, page, size, rows.getTotalElements(), rows.getTotalPages(),
                rows.getContent().stream().map(AuditQueryService::entry).toList());
    }

    private static AuditPage.Entry entry(Object[] row) {
        AuditLog a = (AuditLog) row[0];
        Role role = (Role) row[2];
        return new AuditPage.Entry(a.getId(), a.getEntity(), a.getEntityId(), a.getAction(), a.getChangedBy(),
                (String) row[1], role == null ? null : role.name(), a.getChangedAt(), a.getOldValue(), a.getNewValue());
    }
}
