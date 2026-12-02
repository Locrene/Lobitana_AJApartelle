package edu.cit.lobitana.ajapartelle.audit.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

/** One logged create or update of a booking, payment or expense (NFR-08, FR-038). Never updated or deleted. */
@Entity
@Table(name = "audit_log")
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20, updatable = false)
    private String entity;

    @Column(name = "entity_id", nullable = false, updatable = false)
    private Long entityId;

    @Column(nullable = false, length = 20, updatable = false)
    private String action;

    /** NULL when the system made the change (FR-010). */
    @Column(name = "changed_by", updatable = false)
    private Long changedBy;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private OffsetDateTime changedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "old_value", columnDefinition = "jsonb", updatable = false)
    private Map<String, Object> oldValue;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_value", columnDefinition = "jsonb", updatable = false)
    private Map<String, Object> newValue;

    protected AuditLog() {}

    public AuditLog(String entity, Long entityId, String action, Long changedBy, OffsetDateTime changedAt,
                    Map<String, Object> oldValue, Map<String, Object> newValue) {
        this.entity = entity;
        this.entityId = entityId;
        this.action = action;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
        this.oldValue = oldValue;
        this.newValue = newValue;
    }

    public Long getId() { return id; }
    public String getEntity() { return entity; }
    public Long getEntityId() { return entityId; }
    public String getAction() { return action; }
    public Long getChangedBy() { return changedBy; }
    public OffsetDateTime getChangedAt() { return changedAt; }
    public Map<String, Object> getOldValue() { return oldValue; }
    public Map<String, Object> getNewValue() { return newValue; }
}
