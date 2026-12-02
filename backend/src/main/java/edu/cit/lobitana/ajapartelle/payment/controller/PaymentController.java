package edu.cit.lobitana.ajapartelle.payment.controller;

import edu.cit.lobitana.ajapartelle.auth.security.AuthUser;
import edu.cit.lobitana.ajapartelle.booking.service.StaffBookingService;
import edu.cit.lobitana.ajapartelle.payment.dto.PaymentResponse;
import edu.cit.lobitana.ajapartelle.payment.dto.PaymentResult;
import edu.cit.lobitana.ajapartelle.payment.dto.RecordPaymentRequest;
import edu.cit.lobitana.ajapartelle.payment.service.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Payments of a booking (Appendix E: POST /bookings/{id}/payments; Appendix F: staff and owner record payments).
 * Roles are checked by a URL rule in SecurityConfig and by @PreAuthorize (FR-044).
 */
@RestController
@RequestMapping("/api/v1/bookings/{bookingId}/payments")
@PreAuthorize("hasAnyRole('STAFF','OWNER')")
@Tag(name = "Payments", description = "Cash and GCash payments received at the front desk")
public class PaymentController {
    private final PaymentService paymentService;
    private final StaffBookingService staffService;

    public PaymentController(PaymentService paymentService, StaffBookingService staffService) {
        this.paymentService = paymentService;
        this.staffService = staffService;
    }

    @PostMapping
    @Operation(summary = "Record a cash or GCash payment (FR-027); returns the booking's new balance and paid flag "
            + "(FR-028). 201 when saved, 200 when the same clientRequestId was already saved")
    public ResponseEntity<PaymentResult> record(@AuthenticationPrincipal AuthUser me, @PathVariable Long bookingId,
                                                @Valid @RequestBody RecordPaymentRequest req) {
        PaymentService.Recorded r = paymentService.record(bookingId, me.id(), req);
        PaymentResult body = new PaymentResult(paymentService.view(r.payment()), staffService.get(bookingId));
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(body);
    }

    @GetMapping
    @Operation(summary = "Payments of a booking, oldest first; voided ones stay listed (FR-029)")
    public List<PaymentResponse> list(@PathVariable Long bookingId) {
        return paymentService.list(bookingId);
    }
}
