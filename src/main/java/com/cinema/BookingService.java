package com.cinema;

import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

record BookingRequest(Long movieId, String name, String email, List<String> seats, String requestKey) {}
record Result(Map<String, Object> booking, boolean created) {}

@Service
class BookingService {
    private final JdbcClient db;
    BookingService(JdbcClient db) { this.db = db; }

    static ResponseStatusException error(HttpStatus s, String msg) { return new ResponseStatusException(s, msg); }

    List<Map<String, Object>> movies() {
        return db.sql("SELECT id, title, DATE_FORMAT(show_time,'%d %b %Y, %h:%i %p') showTime, show_time <= NOW() started FROM movies ORDER BY id")
                 .query().listOfRows();
    }

    List<Map<String, Object>> seats(long movieId, boolean availableOnly) {
        if (db.sql("SELECT id FROM movies WHERE id=?").param(movieId).query(Long.class).optional().isEmpty())
            throw error(HttpStatus.NOT_FOUND, "Movie not found");
        String filter = availableOnly ? " AND booking_id IS NULL" : "";
        return db.sql("SELECT id, seat_no seatNo, IF(booking_id IS NULL,'AVAILABLE','BOOKED') status FROM seats WHERE movie_id=?" + filter + " ORDER BY seat_no")
                 .param(movieId).query().listOfRows();
    }

    // One transaction: any exception rolls back the user, booking and seats together.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Result reserve(BookingRequest r) {
        Result earlier = replay(r);
        if (earlier != null) return earlier;

        boolean started = db.sql("SELECT show_time <= NOW() FROM movies WHERE id=?").param(r.movieId())
                .query(Boolean.class).optional()
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Movie not found"));
        if (started) throw error(HttpStatus.CONFLICT, "This movie has already started");

        String email = r.email().trim().toLowerCase();
        db.sql("INSERT INTO users (name,email) VALUES (?,?) ON DUPLICATE KEY UPDATE id=id")
          .params(r.name().trim(), email).update();
        long userId = db.sql("SELECT id FROM users WHERE email=?").param(email).query(Long.class).single();

        BigDecimal subtotal = BigDecimal.valueOf(150L * r.seats().size());
        BigDecimal discount = r.seats().size() >= 4 ? subtotal.multiply(new BigDecimal("0.15")) : BigDecimal.ZERO;
        var key = new GeneratedKeyHolder();
        db.sql("INSERT INTO bookings (user_id,movie_id,subtotal,discount,total,request_key) VALUES (?,?,?,?,?,?)")
          .params(userId, r.movieId(), subtotal, discount, subtotal.subtract(discount), r.requestKey())
          .update(key);
        long id = key.getKey().longValue();

        // The concurrency guard: the row is taken only while it is still free.
        int taken = db.sql("UPDATE seats SET booking_id=:id WHERE movie_id=:movie AND seat_no IN (:seats) AND booking_id IS NULL")
                .param("id", id).param("movie", r.movieId()).param("seats", r.seats()).update();
        if (taken != r.seats().size())
            throw error(HttpStatus.CONFLICT, "One or more selected seats are already booked");
        db.sql("INSERT INTO booking_seats SELECT booking_id, id FROM seats WHERE booking_id=?").param(id).update();
        return new Result(find(id), true);
    }

    // Returns the original booking when the same request key is sent again.
    Result replay(BookingRequest r) {
        var id = db.sql("SELECT id FROM bookings WHERE request_key=?").param(r.requestKey()).query(Long.class).optional();
        if (id.isEmpty()) return null;
        var b = find(id.get());
        boolean same = b.get("email").equals(r.email().trim().toLowerCase())
                && ((Number) b.get("movieId")).longValue() == r.movieId()
                && new HashSet<>(List.of(b.get("seats").toString().split(", "))).equals(new HashSet<>(r.seats()));
        if (!same) throw error(HttpStatus.CONFLICT, "Request key was already used for a different booking");
        return new Result(b, false);
    }

    private static final String SELECT = """
        SELECT CONCAT('BK', b.id) id, u.name userName, u.email, m.id movieId, m.title movie,
          DATE_FORMAT(m.show_time,'%d %b %Y, %h:%i %p') showTime,
          DATE_FORMAT(b.booked_at,'%d %b %Y, %h:%i %p') bookedAt,
          (SELECT GROUP_CONCAT(s.seat_no ORDER BY s.seat_no SEPARATOR ', ')
             FROM booking_seats bs JOIN seats s ON s.id=bs.seat_id WHERE bs.booking_id=b.id) seats,
          b.subtotal, b.discount, b.total, b.status
        FROM bookings b JOIN users u ON u.id=b.user_id JOIN movies m ON m.id=b.movie_id
        """;

    Map<String, Object> find(long id) {
        return db.sql(SELECT + " WHERE b.id=?").param(id).query().listOfRows().stream().findFirst()
                 .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    List<Map<String, Object>> byUser(String email) {
        return db.sql(SELECT + " WHERE u.email=? ORDER BY b.id DESC").param(email.trim().toLowerCase()).query().listOfRows();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Map<String, Object> cancel(long id) {
        int changed = db.sql("UPDATE bookings SET status='CANCELLED' WHERE id=? AND status='CONFIRMED'").param(id).update();
        if (changed == 0) {
            find(id); // 404 if it does not exist
            throw error(HttpStatus.CONFLICT, "Booking is already cancelled");
        }
        db.sql("UPDATE seats SET booking_id=NULL WHERE booking_id=?").param(id).update();
        return find(id);
    }
}
