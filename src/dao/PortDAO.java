package dao;

import model.ChargingPoint;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** CRUD for charging ports. Rows are mapped to ACStandardCharger / DCFastCharger. */
public class PortDAO {

    private ChargingPoint map(ResultSet rs) throws SQLException {
        return ChargingPoint.create(rs.getString("charger_type"), rs.getInt("id"), rs.getInt("station_id"),
                rs.getString("port_code"), rs.getString("connector_type"), rs.getDouble("power_kw"),
                rs.getDouble("base_rate_per_kwh"), rs.getString("status"));
    }

    public List<ChargingPoint> findByStation(int stationId) throws SQLException {
        List<ChargingPoint> list = new ArrayList<>();
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM charging_ports WHERE station_id = ?")) {
            ps.setInt(1, stationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(map(rs));
            }
        }
        return list.stream().sorted(Comparator.comparing(ChargingPoint::getPortCode))
                .collect(Collectors.toList());
    }

    /** Stream filter: keep ports matching the connector (null/blank = keep all). */
    public static List<ChargingPoint> filterByConnector(List<ChargingPoint> ports, String connector) {
        if (connector == null || connector.isEmpty()) return ports;
        return ports.stream().filter(p -> p.isCompatibleWith(connector)).collect(Collectors.toList());
    }

    public void insert(ChargingPoint p) throws SQLException {
        String sql = "INSERT INTO charging_ports (station_id, port_code, charger_type, connector_type, "
                + "power_kw, base_rate_per_kwh, status) VALUES (?,?,?,?,?,?,?)";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, p.getStationId());
            bind(ps, p, 2);
            ps.executeUpdate();
        }
    }

    public void update(ChargingPoint p) throws SQLException {
        String sql = "UPDATE charging_ports SET port_code=?, charger_type=?, connector_type=?, "
                + "power_kw=?, base_rate_per_kwh=?, status=? WHERE id=?";
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, p, 1);
            ps.setInt(7, p.getId());
            ps.executeUpdate();
        }
    }

    public void updateStatus(int portId, String status) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("UPDATE charging_ports SET status=? WHERE id=?")) {
            ps.setString(1, status);
            ps.setInt(2, portId);
            ps.executeUpdate();
        }
    }

    public void delete(int portId) throws SQLException {
        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM charging_ports WHERE id = ?")) {
            ps.setInt(1, portId);
            ps.executeUpdate();
        }
    }

    private void bind(PreparedStatement ps, ChargingPoint p, int start) throws SQLException {
        ps.setString(start, p.getPortCode());
        ps.setString(start + 1, p.getChargerType());
        ps.setString(start + 2, p.getConnectorType());
        ps.setDouble(start + 3, p.getPowerKw());
        ps.setDouble(start + 4, p.getBaseRatePerKwh());
        ps.setString(start + 5, p.getStatus());
    }
}
