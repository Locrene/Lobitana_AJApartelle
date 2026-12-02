package edu.cit.lobitana.ajapartelle.room.service;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;
import edu.cit.lobitana.ajapartelle.room.dto.RoomBoardResponse;
import edu.cit.lobitana.ajapartelle.room.dto.StaffRoomResponse;
import edu.cit.lobitana.ajapartelle.room.entity.RoomStatus;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;
import edu.cit.lobitana.ajapartelle.booking.service.BookingRules;
import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.room.dto.AvailabilityResponse;
import edu.cit.lobitana.ajapartelle.room.dto.RoomRequest;
import edu.cit.lobitana.ajapartelle.room.dto.RoomTypeRequest;
import edu.cit.lobitana.ajapartelle.room.dto.RoomTypeResponse;
import edu.cit.lobitana.ajapartelle.room.entity.Room;
import edu.cit.lobitana.ajapartelle.room.entity.RoomType;
import edu.cit.lobitana.ajapartelle.room.repository.RoomRepository;
import edu.cit.lobitana.ajapartelle.room.repository.RoomTypeRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Room list and availability (FR-001 to FR-003) and owner management of rooms and rates (FR-059, FR-060). */
@Service
public class RoomService {
    private final RoomRepository rooms;
    private final RoomTypeRepository roomTypes;
    private final BookingRepository bookings;
    private final Clock clock;

    public RoomService(RoomRepository rooms, RoomTypeRepository roomTypes, BookingRepository bookings, Clock clock) {
        this.rooms = rooms;
        this.roomTypes = roomTypes;
        this.bookings = bookings;
        this.clock = clock;
    }

    // ---------- public (FR-001, FR-002, FR-003) ----------

    @Transactional(readOnly = true)
    public List<Room> listActive() {
        return rooms.findActiveWithType();
    }

    /** Rooms with no PENDING, CONFIRMED or CHECKED_IN booking sharing a night with the stay (FR-002). */
    @Transactional(readOnly = true)
    public AvailabilityResponse availability(LocalDate checkIn, LocalDate checkOut) {
        BookingRules.validateStay(checkIn, checkOut, LocalDate.now(clock), false);
        int nights = BookingRules.nights(checkIn, checkOut);
        List<AvailabilityResponse.AvailableRoom> free = rooms.findAvailable(checkIn, checkOut, BookingStatus.BLOCKING)
                .stream()
                .map(r -> new AvailabilityResponse.AvailableRoom(r.getId(), r.getRoomNumber(),
                        RoomTypeResponse.from(r.getRoomType()),
                        BookingRules.total(r.getRoomType().getNightlyRate(), nights)))
                .toList();
        return new AvailabilityResponse(checkIn, checkOut, nights, free);
    }

    // ---------- owner: room types and rates (FR-060) ----------

    public List<RoomType> listRoomTypes() {
        return roomTypes.findAllByOrderByNameAsc();
    }

    @Transactional
    public RoomType createRoomType(RoomTypeRequest req) {
        if (roomTypes.existsByNameIgnoreCase(req.name())) throw roomTypeNameTaken();
        RoomType t = new RoomType();
        apply(t, req);
        return roomTypes.saveAndFlush(t);
    }

    /** A new rate applies only to bookings made afterwards: each booking keeps its own rate and total (FR-060). */
    @Transactional
    public RoomType updateRoomType(Long id, RoomTypeRequest req) {
        RoomType t = roomTypes.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Room type not found."));
        if (roomTypes.existsByNameIgnoreCaseAndIdNot(req.name(), id)) throw roomTypeNameTaken();
        apply(t, req);
        return roomTypes.saveAndFlush(t);
    }

    private static void apply(RoomType t, RoomTypeRequest req) {
        t.setName(req.name());
        t.setDescription(req.description());
        t.setCapacity(req.capacity());
        t.setNightlyRate(req.nightlyRate());
    }

    // ---------- owner: rooms (FR-059) ----------

    @Transactional(readOnly = true)
    public List<Room> listAllRooms() {
        return rooms.findAllWithType();
    }

    @Transactional
    public Room createRoom(RoomRequest req) {
        if (rooms.existsByRoomNumber(req.roomNumber())) throw roomNumberTaken();
        Room r = new Room();
        r.setRoomNumber(req.roomNumber());
        r.setRoomType(findRoomType(req.roomTypeId()));
        r.setActive(req.active() == null || req.active());
        return rooms.saveAndFlush(r);
    }

    /**
     * Edits number, type and active flag. A room with a guest staying, or with upcoming PENDING or CONFIRMED
     * bookings, cannot be deactivated (Q11): those bookings would point at a room nobody can see.
     */
    @Transactional
    public Room updateRoom(Long id, RoomRequest req) {
        Room r = rooms.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Room not found."));
        if (rooms.existsByRoomNumberAndIdNot(req.roomNumber(), id)) throw roomNumberTaken();
        boolean active = req.active() == null ? r.isActive() : req.active();
        if (r.isActive() && !active && bookings.roomHasCurrentOrUpcoming(id,
                EnumSet.of(BookingStatus.PENDING, BookingStatus.CONFIRMED), LocalDate.now(clock))) {
            throw new ApiException(HttpStatus.CONFLICT, "ROOM_HAS_UPCOMING_BOOKINGS",
                    "This room has a guest staying or upcoming bookings. Cancel or move them before deactivating the room.");
        }
        r.setRoomNumber(req.roomNumber());
        r.setRoomType(findRoomType(req.roomTypeId()));
        r.setActive(active);
        return rooms.saveAndFlush(r);
    }

    // ---------- staff: room status (FR-025, Q7) ----------

    /** Active rooms with their housekeeping status and the guest checked in, if any. */
    @Transactional(readOnly = true)
    public List<StaffRoomResponse> staffRooms() {
        Map<Long, Booking> inHouse = new HashMap<>();
        for (Booking b : bookings.findCheckedIn()) inHouse.put(b.getRoom().getId(), b);
        return rooms.findActiveWithType().stream().map(r -> toStaffView(r, inHouse.get(r.getId()))).toList();
    }

    /**
     * Room status board (FR-026): active rooms in room-number order with status, current guest and next confirmed
     * arrival (late arrivals included, flagged), and the number of rooms in each status.
     */
    @Transactional(readOnly = true)
    public RoomBoardResponse board() {
        LocalDate today = LocalDate.now(clock);
        Map<Long, Booking> inHouse = new HashMap<>();
        for (Booking b : bookings.findCheckedIn()) inHouse.put(b.getRoom().getId(), b);
        Map<Long, Booking> next = new HashMap<>();
        for (Booking b : bookings.findConfirmedNotEnded(today)) next.putIfAbsent(b.getRoom().getId(), b);

        Map<String, Long> counts = new LinkedHashMap<>();
        for (RoomStatus s : RoomStatus.values()) counts.put(s.name(), 0L);
        List<RoomBoardResponse.BoardRoom> list = rooms.findActiveWithType().stream().map(r -> {
            counts.merge(r.getStatus().name(), 1L, Long::sum);
            Booking cur = inHouse.get(r.getId());
            Booking arr = next.get(r.getId());
            return new RoomBoardResponse.BoardRoom(r.getId(), r.getRoomNumber(), r.getRoomType().getName(),
                    r.getRoomType().getCapacity(), r.getStatus().name(),
                    cur == null ? null : new StaffRoomResponse.CurrentGuest(cur.getId(), cur.getReference(),
                            cur.getGuestName(), cur.getCheckOutDate()),
                    arr == null ? null : new RoomBoardResponse.NextArrival(arr.getId(), arr.getReference(),
                            arr.getGuestName(), arr.getCheckInDate(), arr.getCheckInDate().isBefore(today)));
        }).toList();
        return new RoomBoardResponse(today, counts, list);
    }

    /**
     * Sets AVAILABLE, OCCUPIED or CLEANING (one action, FR-025). The status is the front desk's call (Q7),
     * so it is not tied to bookings; the page asks before marking a room with a guest in it as available.
     */
    @Transactional
    public StaffRoomResponse setStatus(Long roomId, RoomStatus status) {
        Room r = rooms.findByIdForUpdate(roomId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Room not found."));
        r.setStatus(status);
        rooms.saveAndFlush(r);
        Booking current = bookings.findCheckedIn().stream()
                .filter(b -> b.getRoom().getId().equals(roomId)).findFirst().orElse(null);
        return toStaffView(r, current);
    }

    private static StaffRoomResponse toStaffView(Room r, Booking current) {
        return new StaffRoomResponse(r.getId(), r.getRoomNumber(), r.getRoomType().getName(), r.getStatus().name(),
                r.isActive(), current == null ? null : new StaffRoomResponse.CurrentGuest(current.getId(),
                current.getReference(), current.getGuestName(), current.getCheckOutDate()));
    }

    public long countRooms(boolean active) {
        return rooms.countByActive(active);
    }

    public long countRoomTypes() {
        return roomTypes.count();
    }

    private RoomType findRoomType(Long id) {
        return roomTypes.findById(id)
                .orElseThrow(() -> ApiException.invalidField("roomTypeId", "Choose an existing room type."));
    }

    private static ApiException roomTypeNameTaken() {
        return new ApiException(HttpStatus.CONFLICT, "ROOM_TYPE_NAME_TAKEN", "Another room type already has this name.");
    }

    private static ApiException roomNumberTaken() {
        return new ApiException(HttpStatus.CONFLICT, "ROOM_NUMBER_TAKEN", "Another room already has this room number.");
    }
}
