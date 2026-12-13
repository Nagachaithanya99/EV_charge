package model;

/** Something that produces a monetary charge for a usage session. */
public interface Billable {
    /** Total payable amount (INR, GST included) for the requested energy. */
    double calculateChargingCost(double kwh, boolean isPeakHour);

    /** GST rate as a fraction, e.g. 0.18 for 18%. */
    double getGstRate();
}
