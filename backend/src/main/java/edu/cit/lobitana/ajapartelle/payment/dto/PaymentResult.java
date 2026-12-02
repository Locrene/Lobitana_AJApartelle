package edu.cit.lobitana.ajapartelle.payment.dto;

import edu.cit.lobitana.ajapartelle.booking.dto.StaffBookingResponse;

/** A recorded payment and the booking after it, with the new balance and paid flag (FR-027, FR-028). */
public record PaymentResult(PaymentResponse payment, StaffBookingResponse booking) {}
