package dao;

import exception.IncompatibleConnectorException;
import exception.InvalidTimeRangeException;
import exception.SlotAlreadyBookedException;
import exception.StationMaintenanceException;
import model.Booking;
import model.ChargingPoint;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Booking persistence with transactional creation and overlap detection. */
public class BookingDAO {

    public static final int MAX_DURATION_MINUTES = 480;

    private static final String SELECT_JOINED =
            "SELECT b.*, u.full_name, p.port_code, p.connector_type, s.name AS station_name "
            + "FROM bookings b JOIN users u ON u.id = b.user_id "
            + "JOIN charging_ports p ON p.id = b.port_id "
            + "JOIN stations s ON s.id = p.station_id ";

    /**
     * Creates a booking inside a single transaction:
     * lock port row -> check maintenance/connector -> check overlap -> insert -> commit.
     * Any failure rolls the transaction back.
     */
    public Booking createBooking(int userId, ChargingPoint port, String vehicleConnector,
                                 LocalDateTime start, LocalDateTime end, double kwh)
            throws InvalidTimeRangeException, SlotAlreadyBookedException,
                   StationMaintenanceException, IncompatibleConnectorException, SQLException {

        validateTimes(port, start, end, kwh);

        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try {
                // 1. Lock the port (and its station) row so concurrent bookings serialize here.
                String lockSql = "SELECT p.status AS port_status, p.connector_type, s.status AS station_status, "
                        + "s.name AS station_name FROM charging_ports p JOIN stations s ON s.id = p.station_id "
                        + "WHERE p.id = ? FOR UPDATE";
                try (PreparedStatement ps = con.prepareStatement(lockSql)) {
                    ps.setInt(1, port.getId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new SQLException("This charging port no longer exists.");
                        if (!"ACTIVE".equals(rs.getString("station_status"))) {
                            throw new StationMaintenanceException("Station '" + rs.getString("station_name")
                                    + "' is under maintenance.");
                        }
                        if (!ChargingPoint.STATUS_AVAILABLE.equals(rs.getString("port_status"))) {
                            throw new StationMaintenanceException("Port " + port.getPortCode()
                                    + " is under maintenance.");
                        }
                        if (!rs.getString("connector_type").equalsIgnoreCase(vehicleConnector)) {
                            throw new IncompatibleConnectorException("Your vehicle uses " + vehicleConnector
                                    + " but this port has a " + rs.getString("connector_type") + " connector.");
                        }
                    }
                }

                // 2. Interval overlap: existing.start < new_end AND existing.end > new_start
                String overlapSql = "SELECT COUNT(*) FROM bookings WHERE port_id = ? AND status = 'CONFIRMED' "
                        + "AND start_time < ? AND end_time > ?";
                try (PreparedStatement ps = con.prepareStatement(overlapSql)) {
                    ps.setInt(1, port.getId());
                    ps.setTimestamp(2, Timestamp.valueOf(end));
                    ps.setTimestamp(3, Timestamp.valueOf(start));
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        if (rs.getInt(1) > 0) {
                            throw new SlotAlreadyBookedException("Port " + port.getPortCode()
                                    + " is already booked during that time. Please choose another slot or port.");
                        }
                    }
                }

                // 3. Insert, pricing computed here from the port model (not trusted from the UI).
                double cost = port.calculateChargingCost(kwh, start);   // overload: peak derived from start time
                int newId;
                String insertSql = "INSERT INTO bookings (user_id, port_id, start_time, end_time, energy_kwh, "
                        + "total_cost, status) VALUES (?,?,?,?,?,?, 'CONFIRMED')";
                try (PreparedStatement ps = con.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, userId);
                    ps.setInt(2, port.getId());
                    ps.setTimestamp(3, Timestamp.valueOf(start));
                    ps.setTimestamp(4, Timestamp.valueOf(end));
                    ps.setDouble(5, kwh);
                    ps.setDouble(6, cost);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        newId = keys.getInt(1);
                    }
                }
                con.commit();
                port.onBookingConfirmed();

                Booking b = new Booking();
                b.setId(newId);
                b.setUserId(userId);
                b.setPortId(port.getId());
                b.setStartTime(start);
                b.setEndTime(end);
                b.setEnergyKwh(kwh);
                b.setTotalCost(cost);
                b.setStatus(Booking.CONFIRMED);
                return b;
            } catch (Exception e) {
                con.rollback();
                throw e; // precise rethrow: only the declared checked exceptions can reach here
            } finally {
                // Always restore the default mode before the connection is closed/returned.
                try { con.setAutoCommit(true); } catch (SQLException ignored) { /* connection is closing anyway */ }
            }
        }
    }

    private void validateTimes(ChargingPoint port, LocalDateTime start, LocalDateTime end, double kwh)
            throws InvalidTimeRangeException {
        if (start == null || end == null) throw new InvalidTimeRangeException("Start and end time are required.");
        if (!end.isAfter(start)) throw new InvalidTimeRangeException("End time must be after start time.");
        if (start.isBefore(LocalDateTime.now())) throw new InvalidTimeRangeException("Start time is in the past.");
        long minutes = Duration.between(start, end).toMinutes();
        if (minutes < 15) throw new InvalidTimeRangeException("Minimum booking duration is 15 minutes.");
        if (minutes > MAX_DURATION_MINUTES) {
            throw new InvalidTimeRangeException("Maximum booking duration is " + (MAX_DURATION_MINUTES / 60) + " hours.");
        }
        int needed = port.estimateChargeMinutes(kwh);
        if (needed > minutes) {
            throw new InvalidTimeRangeException("Delivering " + kwh + " kWh on this port takes about "
                    + needed + " min, but you booked only " + minutes + " min. Extend the duration.");
        }
    }

    /** Cancels a CONFIRMED booking owned by userId that has not started yet. */
    public boolean cancelBooking(int bookingId, int userId) throws SQLException {
        String sql = "UPDATE bookings SET status = 'CANCELLED' "
                + "WHERE id = ? AND user_id = ? AND status = 'CONFIRMED' AND start_time > ?";
        try (Connection con = DBConnection.getConnection()) {
            con.setAutoCommit(false);
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, bookingId);
                ps.setInt(2, userId);
                ps.setTimestamp(3, Timestamp.valueOf(LocalDateTime.now()));
                int rows = ps.executeUpdate();
                con.commit();
                return rows > 0;
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }

    public List<Booking> findByUser(int userId) throws SQLException {
        return query(SELECT_JOINED + "WHERE b.user_id = ?", userId).stream()
                .sorted(Comparator.comparing(Booking::getStartTime).reversed())
                .collect(Collectors.toList());
    }

    public List<Booking> findAll() throws SQLException {
        return query(SELECT_JOINED, -1).stream()
                .sorted(Comparator.comparing(Booking::getStartTime).reversed())
                .collect(Collectors.toList());
    }

    private List<Booking> query(String sql, int userId) throws SQLException {
        List<Booking> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection()) {
            markFinishedAsCompleted(con);
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                if (userId > 0) ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) list.add(mapBooking(rs));
                }
            }
        }
        return list;
    }

    /** Housekeeping: CONFIRMED bookings whose end time has passed become COMPLETED. */
    private void markFinishedAsCompleted(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE bookings SET status='COMPLETED' WHERE status='CONFIRMED' AND end_time < ?")) {
            ps.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();
        }
    }

    private Booking mapBooking(ResultSet rs) throws SQLException {
        Booking b = new Booking();
        b.setId(rs.getInt("id"));
        b.setUserId(rs.getInt("user_id"));
        b.setPortId(rs.getInt("port_id"));
        b.setStartTime(rs.getTimestamp("start_time").toLocalDateTime());
        b.setEndTime(rs.getTimestamp("end_time").toLocalDateTime());
        b.setEnergyKwh(rs.getDouble("energy_kwh"));
        b.setTotalCost(rs.getDouble("total_cost"));
        b.setStatus(rs.getString("status"));
        b.setUserName(rs.getString("full_name"));
        b.setPortCode(rs.getString("port_code"));
        b.setConnectorType(rs.getString("connector_type"));
        b.setStationName(rs.getString("station_name"));
        return b;
    }

    // ---- Revenue summaries (Stream aggregation over already-loaded bookings) ----

    /** Revenue counts every booking that is not cancelled. */
    public static double totalRevenue(List<Booking> bookings) {
        return bookings.stream().filter(b -> !Booking.CANCELLED.equals(b.getStatus()))
                .mapToDouble(Booking::getTotalCost).sum();
    }

    public static Map<String, Double> revenueByStation(List<Booking> bookings) {
        return bookings.stream().filter(b -> !Booking.CANCELLED.equals(b.getStatus()))
                .collect(Collectors.groupingBy(Booking::getStationName, TreeMap::new,
                        Collectors.summingDouble(Booking::getTotalCost)));
    }
}
