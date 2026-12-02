package edu.cit.lobitana.ajapartelle.audit.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** One page of the activity log (FR-038). changedByName is null for changes made by the system (FR-010). */
public record AuditPage(LocalDate from, LocalDate to, Long userId, int page, int size, long totalItems, int totalPages,
                        List<Entry> items) {

    public record Entry(Long id, String entity, Long entityId, String action, Long changedBy, String changedByName,
                        String changedByRole, OffsetDateTime changedAt, Map<String, Object> oldValue,
                        Map<String, Object> newValue) {}
}
