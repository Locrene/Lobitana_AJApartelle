package edu.cit.lobitana.ajapartelle.booking.dto;

/**
 * Check-out (FR-023). confirmUnpaid = true means staff saw the unpaid-balance warning and chose to
 * continue (FR-024); without it a booking with a balance is refused with 409 UNPAID_BALANCE.
 */
public record CheckOutRequest(boolean confirmUnpaid) {}
