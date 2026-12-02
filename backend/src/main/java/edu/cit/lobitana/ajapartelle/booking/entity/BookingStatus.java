package edu.cit.lobitana.ajapartelle.booking.entity;

import java.util.EnumSet;
import java.util.Set;

/** Booking lifecycle (SRS Appendix C). */
public enum BookingStatus {
    PENDING, CONFIRMED, DECLINED, EXPIRED, CANCELLED, CHECKED_IN, CHECKED_OUT;

    /** Statuses that hold the room for their dates (FR-002, FR-009); same list as the exclusion constraint. */
    public static final Set<BookingStatus> BLOCKING = EnumSet.of(PENDING, CONFIRMED, CHECKED_IN);
}
