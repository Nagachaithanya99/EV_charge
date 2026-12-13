package model;

import java.time.LocalDateTime;

/** A reservation of one charging port for a time interval. */
public class Booking {
    public static final String CONFIRMED = "CONFIRMED";
    public static final String CANCELLED = "CANCELLED";
    public static final String COMPLETED = "COMPLETED";

    private int id;
    private int userId;
    private int portId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private double energyKwh;
    private double totalCost;
    private String status;

    // Joined display fields
    private String userName;
    private String stationName;
    private String portCode;
    private String connectorType;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }
    public int getPortId() { return portId; }
    public void setPortId(int portId) { this.portId = portId; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime t) { this.startTime = t; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime t) { this.endTime = t; }
    public double getEnergyKwh() { return energyKwh; }
    public void setEnergyKwh(double e) { this.energyKwh = e; }
    public double getTotalCost() { return totalCost; }
    public void setTotalCost(double c) { this.totalCost = c; }
    public String getStatus() { return status; }
    public void setStatus(String s) { this.status = s; }
    public String getUserName() { return userName; }
    public void setUserName(String n) { this.userName = n; }
    public String getStationName() { return stationName; }
    public void setStationName(String n) { this.stationName = n; }
    public String getPortCode() { return portCode; }
    public void setPortCode(String p) { this.portCode = p; }
    public String getConnectorType() { return connectorType; }
    public void setConnectorType(String c) { this.connectorType = c; }
}
