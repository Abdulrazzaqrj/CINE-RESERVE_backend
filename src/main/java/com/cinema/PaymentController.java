package com.cinema;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

// Demo payment only: no real money is involved.
@RestController
@RequestMapping("/api/payments")
class PaymentController {
    record PaymentRequest(String bookingId, String paymentMethod) {}

    private final JdbcClient db;
    PaymentController(JdbcClient db) { this.db = db; }

    @PostMapping("/create")
    Map<String, Object> create(@RequestBody PaymentRequest r) {
        if (r.bookingId() == null || !r.bookingId().matches("(?i)(BK)?\\d{1,18}") || r.paymentMethod() == null)
            throw BookingService.error(HttpStatus.BAD_REQUEST, "Invalid payment request");
        long id = Long.parseLong(r.bookingId().replaceAll("\\D", ""));
        String tx = "TXN-" + UUID.randomUUID();
        // The amount comes from the booking, never from the browser.
        int added = db.sql("INSERT INTO payments (transaction_id,booking_id,amount,method) SELECT ?,id,total,? FROM bookings WHERE id=? AND status='CONFIRMED'")
                .params(tx, r.paymentMethod(), id).update();
        if (added == 0) throw BookingService.error(HttpStatus.NOT_FOUND, "Active booking not found");
        return Map.of("transactionId", tx);
    }

    @PostMapping("/{tx}/simulate")
    Map<String, Object> simulate(@PathVariable String tx) {
        int changed = db.sql("UPDATE payments SET status='SUCCESS' WHERE transaction_id=?").param(tx).update();
        if (changed == 0) throw BookingService.error(HttpStatus.NOT_FOUND, "Payment not found");
        return Map.of("status", "SUCCESS");
    }
}
