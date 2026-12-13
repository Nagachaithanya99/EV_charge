-- =====================================================================
-- Smart City EV Charging Station Locator & Booking System  (MySQL 8+)
-- Run:  mysql -u root -p < schema.sql
-- =====================================================================
DROP DATABASE IF EXISTS ev_charging;
CREATE DATABASE ev_charging CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE ev_charging;

-- ---------------------------------------------------------------- users
CREATE TABLE users (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash CHAR(64)     NOT NULL,              -- SHA-256 hex digest
    full_name     VARCHAR(100) NOT NULL,
    role          ENUM('USER','ADMIN') NOT NULL DEFAULT 'USER'
) ENGINE=InnoDB;

-- ------------------------------------------------------------- stations
CREATE TABLE stations (
    id        INT AUTO_INCREMENT PRIMARY KEY,
    name      VARCHAR(100)  NOT NULL,
    address   VARCHAR(255)  NOT NULL,
    zone      VARCHAR(50)   NOT NULL,
    latitude  DECIMAL(9,6)  NOT NULL,
    longitude DECIMAL(9,6)  NOT NULL,
    status    ENUM('ACTIVE','MAINTENANCE') NOT NULL DEFAULT 'ACTIVE',
    INDEX idx_station_zone (zone)
) ENGINE=InnoDB;

-- ------------------------------------------------------ charging_ports
CREATE TABLE charging_ports (
    id                INT AUTO_INCREMENT PRIMARY KEY,
    station_id        INT NOT NULL,
    port_code         VARCHAR(20)  NOT NULL,
    charger_type      ENUM('AC','DC') NOT NULL,
    connector_type    ENUM('TYPE2','CCS2','CHADEMO') NOT NULL,
    power_kw          DECIMAL(6,2) NOT NULL,
    base_rate_per_kwh DECIMAL(6,2) NOT NULL,
    status            ENUM('AVAILABLE','MAINTENANCE') NOT NULL DEFAULT 'AVAILABLE',
    UNIQUE KEY uq_station_port (station_id, port_code),
    CONSTRAINT fk_port_station FOREIGN KEY (station_id)
        REFERENCES stations(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- -------------------------------------------------------------- bookings
CREATE TABLE bookings (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    user_id     INT NOT NULL,
    port_id     INT NOT NULL,
    start_time  DATETIME NOT NULL,
    end_time    DATETIME NOT NULL,
    energy_kwh  DECIMAL(7,2)  NOT NULL,
    total_cost  DECIMAL(10,2) NOT NULL,
    status      ENUM('CONFIRMED','CANCELLED','COMPLETED') NOT NULL DEFAULT 'CONFIRMED',
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_time_order CHECK (end_time > start_time),
    CONSTRAINT fk_booking_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT fk_booking_port FOREIGN KEY (port_id) REFERENCES charging_ports(id) ON DELETE RESTRICT,
    INDEX idx_port_time (port_id, start_time, end_time)   -- speeds up overlap checks
) ENGINE=InnoDB;

-- =====================================================================
-- SEED DATA
-- Logins:  admin / admin123  (ADMIN)     rahul / user123, priya / user123  (USER)
-- =====================================================================
INSERT INTO users (username, password_hash, full_name, role) VALUES
 ('admin', SHA2('admin123',256), 'System Administrator', 'ADMIN'),
 ('rahul', SHA2('user123',256),  'Rahul Sharma',         'USER'),
 ('priya', SHA2('user123',256),  'Priya Nair',           'USER');

INSERT INTO stations (id, name, address, zone, latitude, longitude, status) VALUES
 (1, 'Indiranagar EV Hub',          '100 Feet Road, Indiranagar, Bengaluru 560038',            'East',  12.978400, 77.640800, 'ACTIVE'),
 (2, 'Koramangala Charge Point',    '80 Feet Road, 4th Block, Koramangala, Bengaluru 560034',  'South', 12.935200, 77.624500, 'ACTIVE'),
 (3, 'Whitefield Tech Park Chargers','ITPL Main Road, Whitefield, Bengaluru 560066',            'East',  12.969800, 77.750000, 'ACTIVE'),
 (4, 'Electronic City Fast Plaza',  'Hosur Road, Electronic City Phase 1, Bengaluru 560100',   'South', 12.845200, 77.660200, 'ACTIVE'),
 (5, 'Hebbal Lake View Station',    'Bellary Road, Hebbal, Bengaluru 560024',                  'North', 13.035800, 77.597000, 'ACTIVE');

INSERT INTO charging_ports (id, station_id, port_code, charger_type, connector_type, power_kw, base_rate_per_kwh, status) VALUES
 -- Indiranagar
 (1,  1, 'A1', 'AC', 'TYPE2',   7.40, 12.00, 'AVAILABLE'),
 (2,  1, 'A2', 'AC', 'TYPE2',  22.00, 14.00, 'AVAILABLE'),
 (3,  1, 'D1', 'DC', 'CCS2',   60.00, 18.00, 'AVAILABLE'),
 -- Koramangala
 (4,  2, 'A1', 'AC', 'TYPE2',   7.40, 12.50, 'AVAILABLE'),
 (5,  2, 'D1', 'DC', 'CCS2',   50.00, 19.00, 'AVAILABLE'),
 (6,  2, 'D2', 'DC', 'CHADEMO',50.00, 19.00, 'MAINTENANCE'),
 -- Whitefield
 (7,  3, 'A1', 'AC', 'TYPE2',  11.00, 13.00, 'AVAILABLE'),
 (8,  3, 'A2', 'AC', 'TYPE2',  22.00, 14.50, 'AVAILABLE'),
 (9,  3, 'D1', 'DC', 'CCS2',  120.00, 22.00, 'AVAILABLE'),
 (10, 3, 'D2', 'DC', 'CHADEMO',60.00, 20.00, 'AVAILABLE'),
 -- Electronic City
 (11, 4, 'A1', 'AC', 'TYPE2',   7.40, 11.50, 'AVAILABLE'),
 (12, 4, 'D1', 'DC', 'CCS2',   60.00, 18.50, 'AVAILABLE'),
 (13, 4, 'D2', 'DC', 'CHADEMO',60.00, 18.50, 'AVAILABLE'),
 -- Hebbal
 (14, 5, 'A1', 'AC', 'TYPE2',   7.40, 12.00, 'AVAILABLE'),
 (15, 5, 'A2', 'AC', 'TYPE2',  11.00, 13.00, 'AVAILABLE'),
 (16, 5, 'D1', 'DC', 'CCS2',   30.00, 17.50, 'AVAILABLE');

-- Sample bookings (relative to today so the demo always has current data)
INSERT INTO bookings (user_id, port_id, start_time, end_time, energy_kwh, total_cost, status) VALUES
 (2, 3,  TIMESTAMP(CURDATE(),'00:00:00') - INTERVAL 2 DAY + INTERVAL 10 HOUR,
         TIMESTAMP(CURDATE(),'00:00:00') - INTERVAL 2 DAY + INTERVAL 11 HOUR, 30.00, 654.90, 'COMPLETED'),
 (3, 1,  TIMESTAMP(CURDATE(),'00:00:00') + INTERVAL 1 DAY + INTERVAL 19 HOUR,
         TIMESTAMP(CURDATE(),'00:00:00') + INTERVAL 1 DAY + INTERVAL 22 HOUR, 15.00, 265.50, 'CONFIRMED'),
 (2, 9,  TIMESTAMP(CURDATE(),'00:00:00') + INTERVAL 2 DAY + INTERVAL 9 HOUR,
         TIMESTAMP(CURDATE(),'00:00:00') + INTERVAL 2 DAY + INTERVAL 10 HOUR, 40.00, 1056.10, 'CONFIRMED');
