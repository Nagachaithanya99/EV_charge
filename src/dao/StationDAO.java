package dao;

import model.ChargingStation;
import util.DBConnection;
import util.DistanceUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** CRUD and search queries for charging stations. */
public class StationDAO {

    private ChargingStation map(ResultSet rs) throws SQLException {
        return new ChargingStation(rs.getInt("id"), rs.getString("name"), rs.getString("address"),
                rs.getString("zone"), rs.getDouble("latitude"), rs.getDouble("longitude"),
                rs.getString("status"));
    }

    public List<ChargingStation> findAll() throws SQLException {
        List<ChargingStation> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM stations");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(map(rs));
        }
        return list.stream()
                .sorted(Comparator.comparing(ChargingStation::getName, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    /** Distinct, sorted zone names (Stream pipeline). */
    public List<String> findZones() throws SQLException {
        return findAll().stream().map(ChargingStation::getZone).distinct().sorted()
                .collect(Collectors.toList());
    }

    /**
     * ACTIVE stations having at least one AVAILABLE port (optionally of a given connector),
     * optionally restricted to a zone, sorted nearest-first from (lat, lon).
     */
    public List<ChargingStation> findNearestAvailable(String zone, String connector,
                                                      double lat, double lon) throws SQLException {
        String sql = "SELECT s.*, (SELECT COUNT(*) FROM charging_ports p WHERE p.station_id = s.id "
                + "AND p.status = 'AVAILABLE' AND (? IS NULL OR p.connector_type = ?)) AS avail "
                + "FROM stations s WHERE s.status = 'ACTIVE'";
        List<ChargingStation> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, connector);
            ps.setString(2, connector);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ChargingStation s = map(rs);
                    s.setAvailablePorts(rs.getInt("avail"));
                    list.add(s);
                }
            }
        }
        List<ChargingStation> filtered = list.stream()
                .filter(s -> zone == null || s.getZone().equalsIgnoreCase(zone))
                .filter(s -> s.getAvailablePorts() > 0)
                .collect(Collectors.toList());
        return DistanceUtil.sortByNearest(filtered, lat, lon);
    }

    public int insert(ChargingStation s) throws SQLException {
        String sql = "INSERT INTO stations (name, address, zone, latitude, longitude, status) VALUES (?,?,?,?,?,?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, s);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getInt(1) : -1;
            }
        }
    }

    public void update(ChargingStation s) throws SQLException {
        String sql = "UPDATE stations SET name=?, address=?, zone=?, latitude=?, longitude=?, status=? WHERE id=?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, s);
            ps.setInt(7, s.getId());
            ps.executeUpdate();
        }
    }

    /** Deletes a station and (via FK cascade) its ports. Fails if any port has bookings. */
    public void delete(int stationId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM stations WHERE id = ?")) {
            ps.setInt(1, stationId);
            ps.executeUpdate();
        }
    }

    private void bind(PreparedStatement ps, ChargingStation s) throws SQLException {
        ps.setString(1, s.getName());
        ps.setString(2, s.getAddress());
        ps.setString(3, s.getZone());
        ps.setDouble(4, s.getLatitude());
        ps.setDouble(5, s.getLongitude());
        ps.setString(6, s.getStatus());
    }
}
