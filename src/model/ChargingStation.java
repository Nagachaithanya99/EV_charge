package model;

/** A physical charging station with geographic coordinates. */
public class ChargingStation {
    private int id;
    private String name;
    private String address;
    private String zone;
    private double latitude;
    private double longitude;
    private String status; // ACTIVE or MAINTENANCE

    // Transient, computed values for display (not stored in DB)
    private double distanceKm;
    private int availablePorts;

    public ChargingStation() { }

    public ChargingStation(int id, String name, String address, String zone,
                           double latitude, double longitude, String status) {
        this.id = id; this.name = name; this.address = address; this.zone = zone;
        this.latitude = latitude; this.longitude = longitude; this.status = status;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getZone() { return zone; }
    public void setZone(String zone) { this.zone = zone; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(double distanceKm) { this.distanceKm = distanceKm; }
    public int getAvailablePorts() { return availablePorts; }
    public void setAvailablePorts(int availablePorts) { this.availablePorts = availablePorts; }

    @Override
    public String toString() { return name; }
}
