package model;

import java.time.LocalDateTime;

/**
 * Abstract base for all charging ports. Concrete subclasses supply the tariff
 * and charge-time formulas appropriate for their technology.
 */
public abstract class ChargingPoint implements Bookable, Billable {

    public static final String STATUS_AVAILABLE = "AVAILABLE";
    public static final String STATUS_MAINTENANCE = "MAINTENANCE";

    /** Peak tariff window: 18:00 (inclusive) to 22:00 (exclusive). */
    public static final int PEAK_START_HOUR = 18;
    public static final int PEAK_END_HOUR = 22;

    protected int id;
    protected int stationId;
    protected String portCode;
    protected String connectorType;
    protected double powerKw;
    protected double baseRatePerKwh;
    protected String status;

    protected ChargingPoint(int id, int stationId, String portCode, String connectorType,
                            double powerKw, double baseRatePerKwh, String status) {
        this.id = id;
        this.stationId = stationId;
        this.portCode = portCode;
        this.connectorType = connectorType;
        this.powerKw = powerKw;
        this.baseRatePerKwh = baseRatePerKwh;
        this.status = status;
    }

    /** Cost in INR (GST included) for {@code kwh}, optionally at peak tariff. */
    @Override
    public abstract double calculateChargingCost(double kwh, boolean isPeakHour);

    /** Overload: off-peak cost for {@code kwh}. */
    public double calculateChargingCost(double kwh) {
        return calculateChargingCost(kwh, false);
    }

    /** Overload: peak status is derived from the session start time. */
    public double calculateChargingCost(double kwh, LocalDateTime sessionStart) {
        return calculateChargingCost(kwh, isPeakHour(sessionStart));
    }

    /** Estimated minutes needed to deliver {@code kwh}. */
    public abstract int estimateChargeMinutes(double kwh);

    /** "AC" or "DC" - matches the charger_type DB column. */
    public abstract String getChargerType();

    /** Hook invoked after a booking on this port is committed (updates static counters). */
    public void onBookingConfirmed() { }

    @Override
    public boolean isBookable() { return STATUS_AVAILABLE.equalsIgnoreCase(status); }

    @Override
    public boolean isCompatibleWith(String vehicleConnector) {
        return connectorType != null && connectorType.equalsIgnoreCase(vehicleConnector);
    }

    /** True when the given start time falls inside the peak window. */
    public static boolean isPeakHour(LocalDateTime t) {
        int h = t.getHour();
        return h >= PEAK_START_HOUR && h < PEAK_END_HOUR;
    }

    /** Factory used by DAOs/UI to build the right subclass from the DB charger_type value. */
    public static ChargingPoint create(String chargerType, int id, int stationId, String portCode,
                                       String connectorType, double powerKw, double rate, String status) {
        if ("DC".equalsIgnoreCase(chargerType)) {
            return new DCFastCharger(id, stationId, portCode, connectorType, powerKw, rate, status);
        }
        return new ACStandardCharger(id, stationId, portCode, connectorType, powerKw, rate, status);
    }

    protected static double round2(double v) { return Math.round(v * 100.0) / 100.0; }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public int getStationId() { return stationId; }
    public void setStationId(int stationId) { this.stationId = stationId; }
    public String getPortCode() { return portCode; }
    public void setPortCode(String portCode) { this.portCode = portCode; }
    public String getConnectorType() { return connectorType; }
    public void setConnectorType(String connectorType) { this.connectorType = connectorType; }
    public double getPowerKw() { return powerKw; }
    public void setPowerKw(double powerKw) { this.powerKw = powerKw; }
    public double getBaseRatePerKwh() { return baseRatePerKwh; }
    public void setBaseRatePerKwh(double r) { this.baseRatePerKwh = r; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    @Override
    public String toString() { return portCode + " (" + connectorType + ", " + powerKw + " kW)"; }
}
