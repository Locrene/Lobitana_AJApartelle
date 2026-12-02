package edu.cit.lobitana.ajapartelle.payment.controller;

import edu.cit.lobitana.ajapartelle.auth.security.AuthUser;
import edu.cit.lobitana.ajapartelle.booking.service.StaffBookingService;
import edu.cit.lobitana.ajapartelle.payment.dto.PaymentResult;
import edu.cit.lobitana.ajapartelle.payment.dto.VoidPaymentRequest;
import edu.cit.lobitana.ajapartelle.payment.entity.Payment;
import edu.cit.lobitana.ajapartelle.payment.service.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Owner voids a payment (Appendix E: POST /owner/payments/{id}/void; Appendix F: owner only). OWNER by the
 * /owner/** URL rule and @PreAuthorize (FR-044).
 */
@RestController
@RequestMapping("/api/v1/owner/payments")
@PreAuthorize("hasRole('OWNER')")
@Tag(name = "Owner payments", description = "Voiding payments; payments are never deleted")
public class OwnerPaymentController {
    private final PaymentService paymentService;
    private final StaffBookingService staffService;

    public OwnerPaymentController(PaymentService paymentService, StaffBookingService staffService) {
        this.paymentService = paymentService;
        this.staffService = staffService;
    }

    @PostMapping("/{id}/void")
    @Operation(summary = "Void a payment with a reason; it stays visible but leaves all totals (FR-029). "
            + "400 without a reason, 409 ALREADY_VOIDED on a repeat")
    public PaymentResult voidPayment(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                     @Valid @RequestBody VoidPaymentRequest req) {
        Payment p = paymentService.voidPayment(id, me.id(), req.reason());
        return new PaymentResult(paymentService.view(p), staffService.get(p.getBookingId()));
    }
}
