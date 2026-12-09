package edu.cit.lobitana.ajapartelle.booking.repository;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    // ---------- a guest's own bookings, one page at a time (FR-011; hardening, audit 2.3) ----------
    // The My Bookings tabs: upcoming = checked in, or PENDING/CONFIRMED with a check-out date of today or later;
    // past = checked out, or PENDING/CONFIRMED whose check-out date has passed; cancelled = CANCELLED, DECLINED,
    // EXPIRED. :open is PENDING and CONFIRMED, :ended is CANCELLED, DECLINED and EXPIRED.
    String OWN_FETCH = "select b from Booking b join fetch b.room r join fetch r.roomType where b.guestUserId = :guestUserId";
    String OWN_COUNT = "select count(b) from Booking b where b.guestUserId = :guestUserId";
    String UPCOMING = " and (b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_IN"
            + " or (b.status in :open and b.checkOutDate >= :today))";
    String PAST = " and (b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_OUT"
            + " or (b.status in :open and b.checkOutDate < :today))";
    String CANCELLED = " and b.status in :ended";

    /** All of a guest's bookings, newest first. */
    @Query(value = OWN_FETCH + " order by b.createdAt desc, b.id desc", countQuery = OWN_COUNT)
    Page<Booking> findOwn(Long guestUserId, Pageable page);

    /** Upcoming tab, soonest check-in first. */
    @Query(value = OWN_FETCH + UPCOMING + " order by b.checkInDate asc, b.id asc", countQuery = OWN_COUNT + UPCOMING)
    Page<Booking> findOwnUpcoming(Long guestUserId, Collection<BookingStatus> open, LocalDate today, Pageable page);

    /** Past tab, latest check-in first. */
    @Query(value = OWN_FETCH + PAST + " order by b.checkInDate desc, b.id desc", countQuery = OWN_COUNT + PAST)
    Page<Booking> findOwnPast(Long guestUserId, Collection<BookingStatus> open, LocalDate today, Pageable page);

    /** Cancelled tab, latest check-in first. */
    @Query(value = OWN_FETCH + CANCELLED + " order by b.checkInDate desc, b.id desc", countQuery = OWN_COUNT + CANCELLED)
    Page<Booking> findOwnCancelled(Long guestUserId, Collection<BookingStatus> ended, Pageable page);

    @Query(OWN_COUNT + UPCOMING)
    long countOwnUpcoming(Long guestUserId, Collection<BookingStatus> open, LocalDate today);

    @Query(OWN_COUNT + PAST)
    long countOwnPast(Long guestUserId, Collection<BookingStatus> open, LocalDate today);

    @Query(OWN_COUNT + CANCELLED)
    long countOwnCancelled(Long guestUserId, Collection<BookingStatus> ended);

    @Query("select b from Booking b join fetch b.room r join fetch r.roomType where b.id = :id")
    Optional<Booking> findWithRoom(Long id);

    @Query("select b.room.id from Booking b where b.id = :id")
    Optional<Long> findRoomIdById(Long id);

    /** Every status change reads the booking under a row lock, so two changes cannot race. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b join fetch b.room r join fetch r.roomType where b.id = :id")
    Optional<Booking> findByIdForUpdate(Long id);

    /** Bookings that keep a room busy now or later, used before deactivating it (FR-059). */
    @Query("""
            select count(b) > 0 from Booking b where b.room.id = :roomId and (
                b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_IN
                or (b.status in :upcoming and b.checkOutDate > :today))""")
    boolean roomHasCurrentOrUpcoming(Long roomId, Collection<BookingStatus> upcoming, LocalDate today);

    /** Another guest still checked in to this room (late check-out), which blocks a check-in (Q6). */
    @Query("""
            select count(b) > 0 from Booking b where b.room.id = :roomId and b.id <> :bookingId
            and b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_IN""")
    boolean roomHasOtherGuestCheckedIn(Long roomId, Long bookingId);

    /** Active stays and upcoming stays of one guest, nearest check-in first (guest dashboard). */
    @Query("""
            select b from Booking b join fetch b.room r join fetch r.roomType
            where b.guestUserId = :guestUserId and b.status in :statuses and b.checkOutDate > :today
            order by b.checkInDate asc, b.id asc""")
    List<Booking> findCurrentAndUpcoming(Long guestUserId, Collection<BookingStatus> statuses, LocalDate today);

    // ---------- staff Today screen (FR-014, FR-021, Q4) ----------

    /** Pending requests that can still be answered, oldest first (FR-014). */
    @Query("""
            select b from Booking b join fetch b.room r join fetch r.roomType
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.PENDING and b.expiresAt > :now
            order by b.createdAt asc, b.id asc""")
    List<Booking> findOpenRequests(OffsetDateTime now);

    /** Arrivals: CONFIRMED with check-in today or earlier (late arrivals included). */
    @Query("""
            select b from Booking b join fetch b.room r join fetch r.roomType
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CONFIRMED
            and b.checkInDate <= :today order by b.checkInDate asc, r.roomNumber asc""")
    List<Booking> findArrivals(LocalDate today);

    /** In-house: CHECKED_IN and leaving after today. */
    @Query("""
            select b from Booking b join fetch b.room r join fetch r.roomType
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_IN
            and b.checkOutDate > :today order by b.checkOutDate asc, r.roomNumber asc""")
    List<Booking> findInHouse(LocalDate today);

    /** Departures: CHECKED_IN with check-out today or earlier (overstays included). */
    @Query("""
            select b from Booking b join fetch b.room r join fetch r.roomType
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_IN
            and b.checkOutDate <= :today order by b.checkOutDate asc, r.roomNumber asc""")
    List<Booking> findDepartures(LocalDate today);

    /** Every guest currently checked in, for the room status list. */
    @Query("""
            select b from Booking b join fetch b.room r
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_IN""")
    List<Booking> findCheckedIn();

    /** Confirmed stays not yet ended, earliest check-in first: the next arrival of each room (FR-026). */
    @Query("""
            select b from Booking b join fetch b.room r
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CONFIRMED
            and b.checkOutDate > :today order by b.checkInDate asc, b.id asc""")
    List<Booking> findConfirmedNotEnded(LocalDate today);

    /** Staff booking list: by status and check-in date range, upcoming first, one page at a time (audit 2.3). */
    @Query(value = """
            select b from Booking b join fetch b.room r join fetch r.roomType
            where b.status in :statuses and b.checkInDate >= :from and b.checkInDate <= :to
            order by b.checkInDate asc, b.createdAt asc, b.id asc""",
            countQuery = """
            select count(b) from Booking b
            where b.status in :statuses and b.checkInDate >= :from and b.checkInDate <= :to""")
    Page<Booking> findForStaff(Collection<BookingStatus> statuses, LocalDate from, LocalDate to, Pageable page);

    // ---------- owner dashboard (FR-035, Q10) ----------

    /** Active rooms with a guest checked in. */
    @Query("""
            select count(distinct b.room.id) from Booking b
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.CHECKED_IN and b.room.active = true""")
    long countOccupiedRooms();

    /** Pending requests that can still be answered (same rule as the Today screen). */
    @Query("""
            select count(b) from Booking b
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.PENDING and b.expiresAt > :now""")
    long countOpenRequests(OffsetDateTime now);

    // ---------- expiry job (FR-010) ----------

    /** PENDING requests past their expiry, locked; rows a staff member is changing right now are skipped. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2")) // SKIP LOCKED
    @Query("""
            select b from Booking b join fetch b.room
            where b.status = edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus.PENDING and b.expiresAt <= :now
            order by b.expiresAt asc, b.id asc""")
    List<Booking> findExpirable(OffsetDateTime now, Pageable page);
}
