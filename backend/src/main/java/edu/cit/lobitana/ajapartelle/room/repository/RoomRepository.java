package edu.cit.lobitana.ajapartelle.room.repository;

import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;
import edu.cit.lobitana.ajapartelle.room.entity.Room;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {

    /** Every room, active or not, for the owner (FR-059). */
    @Query("select r from Room r join fetch r.roomType order by r.roomNumber")
    List<Room> findAllWithType();

    /** Active rooms shown to everyone (FR-001). */
    @Query("select r from Room r join fetch r.roomType where r.active = true order by r.roomNumber")
    List<Room> findActiveWithType();

    /**
     * Active rooms with no blocking booking that shares a night with [checkIn, checkOut) (FR-002).
     * Same rule as the exclusion constraint, so a room listed here can be booked unless someone is faster.
     */
    @Query("""
            select r from Room r join fetch r.roomType where r.active = true and not exists (
                select 1 from Booking b where b.room = r and b.status in :blocking
                and b.checkInDate < :checkOut and b.checkOutDate > :checkIn)
            order by r.roomNumber""")
    List<Room> findAvailable(LocalDate checkIn, LocalDate checkOut, Collection<BookingStatus> blocking);

    /**
     * An active room read under a shared lock while a booking is saved, so the owner cannot deactivate it
     * at the same moment (FR-059); bookings of the same room do not block each other here.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select r from Room r join fetch r.roomType where r.id = :id and r.active = true")
    Optional<Room> findActiveByIdForShare(Long id);

    /** Any room (active or not) under a shared lock: a booking's current room while its stay is changed (FR-018). */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select r from Room r join fetch r.roomType where r.id = :id")
    Optional<Room> findByIdForShare(Long id);

    /** Owner edits read the room under an exclusive lock (see findActiveByIdForShare). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r join fetch r.roomType where r.id = :id")
    Optional<Room> findByIdForUpdate(Long id);

    boolean existsByRoomNumber(String roomNumber);
    boolean existsByRoomNumberAndIdNot(String roomNumber, Long id);
    long countByActive(boolean active);
}
