-- Run inside an EMPTY database.
CREATE TABLE users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  email VARCHAR(150) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NULL
);
CREATE TABLE movies (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(150) NOT NULL,
  show_time DATETIME NOT NULL
);
CREATE TABLE bookings (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  movie_id BIGINT NOT NULL,
  booked_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  subtotal DECIMAL(8,2) NOT NULL,
  discount DECIMAL(8,2) NOT NULL,
  total DECIMAL(8,2) NOT NULL,
  status ENUM('CONFIRMED','CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
  request_key VARCHAR(64) NOT NULL UNIQUE,
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (movie_id) REFERENCES movies(id)
) AUTO_INCREMENT = 1001;
CREATE TABLE seats (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  movie_id BIGINT NOT NULL,
  seat_no VARCHAR(3) NOT NULL,
  booking_id BIGINT NULL,            -- NULL means available
  UNIQUE (movie_id, seat_no),
  FOREIGN KEY (movie_id) REFERENCES movies(id),
  FOREIGN KEY (booking_id) REFERENCES bookings(id)
);
CREATE TABLE booking_seats (         -- kept after cancellation, for history
  booking_id BIGINT NOT NULL,
  seat_id BIGINT NOT NULL,
  PRIMARY KEY (booking_id, seat_id),
  FOREIGN KEY (booking_id) REFERENCES bookings(id),
  FOREIGN KEY (seat_id) REFERENCES seats(id)
);
INSERT INTO movies (title, show_time) VALUES
  ('Devara', NOW() + INTERVAL 2 DAY),
  ('Kalki 2898 AD', NOW() + INTERVAL 3 DAY),
  ('RRR (already started)', NOW() - INTERVAL 1 HOUR);
INSERT INTO seats (movie_id, seat_no)
SELECT m.id, CONCAT(r.c, n.n) FROM movies m
CROSS JOIN (SELECT 'A' c UNION SELECT 'B' UNION SELECT 'C' UNION SELECT 'D') r
CROSS JOIN (SELECT 1 n UNION SELECT 2 UNION SELECT 3 UNION SELECT 4 UNION SELECT 5) n;
CREATE TABLE payments (
  transaction_id VARCHAR(50) PRIMARY KEY,
  booking_id BIGINT NOT NULL,
  amount DECIMAL(8,2) NOT NULL,
  method VARCHAR(20) NOT NULL,
  status VARCHAR(10) NOT NULL DEFAULT 'PENDING',
  FOREIGN KEY (booking_id) REFERENCES bookings(id)
);
