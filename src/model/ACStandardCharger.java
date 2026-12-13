package model;

/** Slow/standard AC charger (Type 2). Simple per-kWh tariff. */
public class ACStandardCharger extends ChargingPoint {

    public static final double GST_RATE = 0.18;
    public static final double PEAK_MULTIPLIER = 1.25;
    private static final double EFFICIENCY = 0.90;   // charging losses

    private static int sessionCount = 0;             // bookings made on AC ports this run

    public ACStandardCharger(int id, int stationId, String portCode, String connectorType,
                             double powerKw, double rate, String status) {
        super(id, stationId, portCode, connectorType, powerKw, rate, status);
    }

    @Override
    public double calculateChargingCost(double kwh, boolean isPeakHour) {
        double energy = kwh * baseRatePerKwh * (isPeakHour ? PEAK_MULTIPLIER : 1.0);
        return round2(energy * (1 + GST_RATE));
    }

    @Override
    public int estimateChargeMinutes(double kwh) {
        return (int) Math.ceil(kwh / (powerKw * EFFICIENCY) * 60.0);
    }

    @Override public double getGstRate() { return GST_RATE; }
    @Override public String getChargerType() { return "AC"; }

    @Override
    public void onBookingConfirmed() { incrementSessions(); }

    private static synchronized void incrementSessions() { sessionCount++; }
    public static synchronized int getSessionCount() { return sessionCount; }
}
