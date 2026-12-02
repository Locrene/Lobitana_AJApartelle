package edu.cit.lobitana.ajapartelle.booking.dto;

import java.time.LocalDate;
import java.util.List;

/** The staff Today screen: four sections, each with a count (FR-021); pending requests oldest first (FR-014). */
public record TodayResponse(LocalDate date, Section pending, Section arrivals, Section inHouse, Section departures) {

    public record Section(int count, List<StaffBookingResponse> items) {
        public static Section of(List<StaffBookingResponse> items) {
            return new Section(items.size(), items);
        }
    }
}
