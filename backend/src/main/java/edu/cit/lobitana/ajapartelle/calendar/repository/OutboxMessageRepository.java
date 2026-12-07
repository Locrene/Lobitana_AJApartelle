package edu.cit.lobitana.ajapartelle.calendar.repository;

import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage;
import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface OutboxMessageRepository extends JpaRepository<OutboxMessage, Long> {

    /** Ids of rows that are due, oldest first. */
    @Query("""
            select m.id from OutboxMessage m
            where m.status = edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage.Status.PENDING
              and m.nextAttemptAt <= :now order by m.id asc""")
    List<Long> findDueIds(OffsetDateTime now, Pageable limit);

    /**
     * Claims a due row by moving its next attempt into the future (a lease), so two workers never send it at the
     * same time and a crash mid-call simply retries later.
     */
    @Modifying
    @Query("""
            update OutboxMessage m set m.nextAttemptAt = :lease
            where m.id = :id and m.status = edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage.Status.PENDING
              and m.nextAttemptAt <= :now""")
    int claim(Long id, OffsetDateTime now, OffsetDateTime lease);

    /** Updates of one booking are sent in order: a row waits while an older row of the same booking is pending. */
    @Query("""
            select count(m) > 0 from OutboxMessage m
            where m.bookingId = :bookingId and m.id < :id
              and m.status = edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage.Status.PENDING""")
    boolean hasOlderPending(Long bookingId, Long id);

    /** The newest row of a booking (booking page: synced, waiting or failed). */
    Optional<OutboxMessage> findFirstByBookingIdOrderByIdDesc(Long bookingId);

    long countByStatus(Status status);

    Page<OutboxMessage> findByStatusOrderByIdDesc(Status status, Pageable page);
}
