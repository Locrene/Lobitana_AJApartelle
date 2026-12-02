package edu.cit.lobitana.ajapartelle.payment.repository;

import edu.cit.lobitana.ajapartelle.payment.entity.Payment;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** Sum of valid (not voided) payments of one booking (FR-028). */
    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.bookingId = :bookingId and p.voidedAt is null")
    BigDecimal sumValid(Long bookingId);

    /** Sum of valid payments per booking, for lists: rows of {bookingId, sum}. */
    @Query("""
            select p.bookingId, sum(p.amount) from Payment p
            where p.bookingId in :bookingIds and p.voidedAt is null group by p.bookingId""")
    List<Object[]> sumValidByBooking(Collection<Long> bookingIds);

    /** Payments of one booking with the name of the staff member who received each, oldest first. */
    @Query("""
            select p, u.fullName from Payment p, edu.cit.lobitana.ajapartelle.user.entity.User u
            where u.id = p.receivedBy and p.bookingId = :bookingId order by p.receivedAt asc, p.id asc""")
    List<Object[]> findWithReceiverName(Long bookingId);

    Optional<Payment> findByClientRequestId(String clientRequestId);

    @Query("select p.bookingId from Payment p where p.id = :id")
    Optional<Long> findBookingIdById(Long id);

    /** A payment read under a row lock before it is voided (FR-029). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(Long id);

    /** Income in a time window: valid payments only (FR-035). */
    @Query("""
            select coalesce(sum(p.amount), 0) from Payment p
            where p.voidedAt is null and p.receivedAt >= :from and p.receivedAt < :to""")
    BigDecimal sumValidReceivedBetween(OffsetDateTime from, OffsetDateTime to);
}
