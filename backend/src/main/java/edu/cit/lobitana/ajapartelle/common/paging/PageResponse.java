package edu.cit.lobitana.ajapartelle.common.paging;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * One page of a list that can grow (hardening, audit 2.3). Same paging fields as the activity log page (FR-038):
 * page is counted from 0, size is the page size asked for, totalItems and totalPages cover the whole filtered list.
 */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    /** Maps one page of rows; the mapper gets the whole page at once, so it can read related data in one query. */
    public static <E, T> PageResponse<T> of(Page<E> rows, Function<List<E>, List<T>> mapper) {
        return new PageResponse<>(mapper.apply(rows.getContent()), rows.getNumber(), rows.getSize(),
                rows.getTotalElements(), rows.getTotalPages());
    }
}
