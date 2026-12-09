package edu.cit.lobitana.ajapartelle.common.paging;

import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import org.springframework.data.domain.PageRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/** Checks the page and size query parameters of every paged list the same way (hardening, audit 2.3). */
public final class Paging {
    /** Page size when none is given (staff booking list, a guest's bookings). */
    public static final int DEFAULT_SIZE = 20;
    /** Largest page size of the booking lists. */
    public static final int MAX_SIZE = 100;

    private Paging() {}

    /** 400 VALIDATION_ERROR with a field error on page and/or size when they are out of range. */
    public static PageRequest request(int page, int size, int maxSize) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (page < 0) errors.put("page", "Page must be 0 or more.");
        if (size < 1 || size > maxSize) errors.put("size", "Page size must be 1 to " + maxSize + ".");
        if (!errors.isEmpty()) throw ApiException.invalidFields(errors);
        return PageRequest.of(page, size);
    }
}
