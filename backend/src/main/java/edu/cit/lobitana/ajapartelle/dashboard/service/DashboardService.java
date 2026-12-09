package edu.cit.lobitana.ajapartelle.dashboard.service;

import edu.cit.lobitana.ajapartelle.booking.dto.BookingResponse;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;
import edu.cit.lobitana.ajapartelle.booking.service.BookingService;
import edu.cit.lobitana.ajapartelle.calendar.client.CalendarGateway;
import edu.cit.lobitana.ajapartelle.calendar.entity.OutboxMessage;
import edu.cit.lobitana.ajapartelle.calendar.repository.OutboxMessageRepository;
import edu.cit.lobitana.ajapartelle.expense.service.ExpenseService;
import edu.cit.lobitana.ajapartelle.payment.service.PaymentService;
import edu.cit.lobitana.ajapartelle.room.service.RoomService;
import edu.cit.lobitana.ajapartelle.user.entity.Role;
import edu.cit.lobitana.ajapartelle.user.entity.User;
import edu.cit.lobitana.ajapartelle.user.repository.UserRepository;
import edu.cit.lobitana.ajapartelle.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the role dashboards (SRS Appendix F) from real data only. The staff Today screen is GET /staff/today
 * (FR-021); the owner dashboard carries the FR-035 figures.
 */
@Service
public class DashboardService {
    private final UserService userService;
    private final UserRepository users;
    private final BookingService bookingService;
    private final RoomService roomService;
    private final BookingRepository bookings;
    private final PaymentService paymentService;
    private final ExpenseService expenseService;
    private final OutboxMessageRepository outbox;
    private final CalendarGateway calendarGateway;
    private final Clock clock;

    public DashboardService(UserService userService, UserRepository users, BookingService bookingService,
                            RoomService roomService, BookingRepository bookings, PaymentService paymentService,
                            ExpenseService expenseService, OutboxMessageRepository outbox,
                            CalendarGateway calendarGateway, Clock clock) {
        this.userService = userService;
        this.users = users;
        this.bookingService = bookingService;
        this.roomService = roomService;
        this.bookings = bookings;
        this.paymentService = paymentService;
        this.expenseService = expenseService;
        this.outbox = outbox;
        this.calendarGateway = calendarGateway;
        this.clock = clock;
    }

    /**
     * FR-035: rooms occupied versus total rooms (Q10: active rooms with a checked-in guest), today's income (valid
     * payments received today), today's expenses (expense date today) and pending requests, all read when the
     * dashboard loads, so every transaction saved up to that moment is included.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> ownerToday() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        LocalDate today = LocalDate.now(clock);
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("date", today);
        t.put("asOf", now);
        t.put("occupiedRooms", bookings.countOccupiedRooms());
        t.put("totalRooms", roomService.countRooms(true));
        t.put("todayIncome", paymentService.incomeOn(today).setScale(2, RoundingMode.HALF_UP));
        t.put("todayExpenses", expenseService.totalOn(today));
        t.put("pendingRequests", bookings.countOpenRequests(now));
        return t;
    }

    /** Own details, plus current and upcoming bookings with the nearest one first (FR-011). */
    public Map<String, Object> guest(Long userId) {
        User u = userService.getById(userId);
        List<BookingResponse> upcoming = bookingService.listCurrentAndUpcoming(userId);
        Map<String, Object> bookings = new LinkedHashMap<>();
        bookings.put("upcoming", upcoming.size());
        bookings.put("pending", upcoming.stream().filter(b -> "PENDING".equals(b.status())).count());
        bookings.put("next", upcoming.isEmpty() ? null : upcoming.get(0));
        // My Bookings tab counts, counted apart from the paged list so they stay right on every page (audit 2.3).
        bookings.put("tabs", bookingService.tabCounts(userId));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("role", "GUEST");
        body.put("fullName", u.getFullName());
        body.put("email", u.getEmail());
        body.put("mobileNumber", u.getMobileNumber());
        body.put("memberSince", u.getCreatedAt());
        body.put("bookings", bookings);
        return body;
    }

    public Map<String, Object> staff(Long userId) {
        User u = userService.getById(userId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("role", u.getRole().name());
        body.put("fullName", u.getFullName());
        body.put("activeStaff", users.countByRoleAndActive(Role.STAFF, true));
        body.put("activeRooms", roomService.countRooms(true));
        return body;
    }

    public Map<String, Object> owner(Long userId) {
        User u = userService.getById(userId);
        Map<String, Object> accounts = new LinkedHashMap<>();
        accounts.put("guests", users.countByRole(Role.GUEST));
        accounts.put("staff", users.countByRole(Role.STAFF));
        accounts.put("activeStaff", users.countByRoleAndActive(Role.STAFF, true));
        accounts.put("owners", users.countByRole(Role.OWNER));
        Map<String, Object> rooms = new LinkedHashMap<>();
        rooms.put("active", roomService.countRooms(true));
        rooms.put("inactive", roomService.countRooms(false));
        rooms.put("roomTypes", roomService.countRoomTypes());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("role", "OWNER");
        body.put("fullName", u.getFullName());
        body.put("today", ownerToday());
        body.put("accounts", accounts);
        body.put("rooms", rooms);
        // Google Calendar sync at a glance (FR-051): failed updates are shown to the owner.
        Map<String, Object> calendar = new LinkedHashMap<>();
        calendar.put("enabled", calendarGateway.isEnabled());
        calendar.put("waiting", outbox.countByStatus(OutboxMessage.Status.PENDING));
        calendar.put("failed", outbox.countByStatus(OutboxMessage.Status.FAILED));
        body.put("calendar", calendar);
        return body;
    }
}
