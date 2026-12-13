package model;

/** DC fast charger (CCS2/CHAdeMO). Higher tariff, flat session fee, tapered charge curve. */
public class DCFastCharger extends ChargingPoint {

    public static final double GST_RATE = 0.18;
    public static final double PEAK_MULTIPLIER = 1.40;
    public static final double SESSION_FEE = 15.0;       // flat INR fee per session
    private static final double EFFICIENCY = 0.92;
    private static final double HANDSHAKE_MINUTES = 3;   // vehicle/charger negotiation

    private static int sessionCount = 0;

    public DCFastCharger(int id, int stationId, String portCode, String connectorType,
                         double powerKw, double rate, String status) {
        super(id, stationId, portCode, connectorType, powerKw, rate, status);
    }

    @Override
    public double calculateChargingCost(double kwh, boolean isPeakHour) {
        double energy = kwh * baseRatePerKwh * (isPeakHour ? PEAK_MULTIPLIER : 1.0);
        return round2((energy + SESSION_FEE) * (1 + GST_RATE));
    }

    /** First 80% at full power, last 20% at half speed (battery taper), plus handshake time. */
    @Override
    public int estimateChargeMinutes(double kwh) {
        double effKw = powerKw * EFFICIENCY;
        double hours = (0.8 * kwh) / effKw + (0.2 * kwh) / (effKw * 0.5);
        return (int) Math.ceil(hours * 60.0 + HANDSHAKE_MINUTES);
    }

    @Override public double getGstRate() { return GST_RATE; }
    @Override public String getChargerType() { return "DC"; }

    @Override
    public void onBookingConfirmed() { incrementSessions(); }

    private static synchronized void incrementSessions() { sessionCount++; }
    public static synchronized int getSessionCount() { return sessionCount; }
}
