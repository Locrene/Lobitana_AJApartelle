package edu.cit.lobitana.ajapartelle.audit.service;

import edu.cit.lobitana.ajapartelle.audit.entity.AuditLog;
import edu.cit.lobitana.ajapartelle.audit.repository.AuditLogRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Writes the audit trail for every create and update of bookings, payments and expenses (NFR-08, FR-038).
 * It must run inside the caller's transaction, so the change and its audit row are saved or rolled back together.
 */
@Service
public class AuditService {
    public static final String BOOKING = "BOOKING";
    public static final String PAYMENT = "PAYMENT";
    public static final String EXPENSE = "EXPENSE";

    private final AuditLogRepository auditLogs;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogs, Clock clock) {
        this.auditLogs = auditLogs;
        this.clock = clock;
    }

    /**
     * @param changedBy the signed-in user, or null for a change made by the system (FR-010)
     * @param oldValue  the record before the change (null for a create)
     * @param newValue  the record after the change
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String entity, Long entityId, String action, Long changedBy,
                       Map<String, Object> oldValue, Map<String, Object> newValue) {
        auditLogs.save(new AuditLog(entity, entityId, action, changedBy, OffsetDateTime.now(clock), oldValue, newValue));
    }
}
