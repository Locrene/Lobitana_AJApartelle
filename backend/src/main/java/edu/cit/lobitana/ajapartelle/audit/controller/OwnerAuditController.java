package edu.cit.lobitana.ajapartelle.audit.controller;

import edu.cit.lobitana.ajapartelle.audit.dto.AuditPage;
import edu.cit.lobitana.ajapartelle.audit.service.AuditQueryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Activity log (Appendix E: GET /owner/audit; Appendix F: owner only, by the /owner/** URL rule too). */
@RestController
@RequestMapping("/api/v1/owner/audit")
@PreAuthorize("hasRole('OWNER')")
@Tag(name = "Owner activity log", description = "Every create and update of bookings, payments and expenses")
public class OwnerAuditController {
    private final AuditQueryService auditQuery;

    public OwnerAuditController(AuditQueryService auditQuery) {
        this.auditQuery = auditQuery;
    }

    @GetMapping
    @Operation(summary = "Activity log, newest first, filtered by date range (Manila dates, inclusive) and user (FR-038)")
    public AuditPage search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return auditQuery.search(from, to, userId, page, size);
    }
}
