package com.cinema;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    record Credentials(String name, String email, String password) {}

    private final JdbcClient db;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    AuthController(JdbcClient db) { this.db = db; }

    @PostMapping("/register")
    Map<String, Object> register(@RequestBody Credentials c) {
        if (c.name() == null || c.name().isBlank() || c.email() == null || c.email().isBlank()
                || c.password() == null || c.password().length() < 8 || c.password().length() > 72)
            throw BookingService.error(HttpStatus.BAD_REQUEST, "Enter name, email and a password of 8 to 72 characters");
        String email = c.email().trim().toLowerCase();
        var existing = db.sql("SELECT COUNT(*) FROM users WHERE email=? AND password_hash IS NOT NULL")
                .param(email).query(Long.class).single();
        if (existing > 0) throw BookingService.error(HttpStatus.CONFLICT, "Email is already registered");
        db.sql("INSERT INTO users (name,email,password_hash) VALUES (?,?,?) ON DUPLICATE KEY UPDATE name=VALUES(name), password_hash=VALUES(password_hash)")
                .params(c.name().trim(), email, encoder.encode(c.password())).update();
        return Map.of("message", "Registered");
    }

    @PostMapping("/login")
    Map<String, Object> login(@RequestBody Credentials c) {
        var wrong = BookingService.error(HttpStatus.UNAUTHORIZED, "Wrong email or password");
        if (c.email() == null || c.password() == null) throw wrong;
        var user = db.sql("SELECT id, name, email, password_hash FROM users WHERE email=?")
                .param(c.email().trim().toLowerCase()).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> wrong);
        String hash = (String) user.get("password_hash");
        if (hash == null || !encoder.matches(c.password(), hash)) throw wrong;
        return Map.of("id", user.get("id"), "name", user.get("name"), "email", user.get("email"));
    }
}
