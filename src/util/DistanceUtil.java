package util;

import model.ChargingStation;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Geographic helpers: Haversine distance and nearest-first sorting. */
public final class DistanceUtil {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    /** Well-known Bengaluru reference points a user can pick as "my location" (lat, lon). */
    public static final Map<String, double[]> LANDMARKS;
    static {
        Map<String, double[]> m = new LinkedHashMap<>();
        m.put("MG Road", new double[]{12.9756, 77.6068});
        m.put("Majestic (KSR Station)", new double[]{12.9783, 77.5724});
        m.put("Indiranagar", new double[]{12.9719, 77.6412});
        m.put("Koramangala", new double[]{12.9352, 77.6245});
        m.put("Whitefield", new double[]{12.9698, 77.7500});
        m.put("Electronic City", new double[]{12.8452, 77.6602});
        m.put("Hebbal", new double[]{13.0358, 77.5970});
        m.put("Jayanagar", new double[]{12.9250, 77.5938});
        LANDMARKS = Collections.unmodifiableMap(m);
    }

    private DistanceUtil() { }

    /** Great-circle distance in kilometres between two lat/lon points. */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Overload: sort nearest-first from a named Bengaluru landmark. */
    public static List<ChargingStation> sortByNearest(List<ChargingStation> stations, String landmark) {
        double[] p = LANDMARKS.get(landmark);
        if (p == null) throw new IllegalArgumentException("Unknown landmark: " + landmark);
        return sortByNearest(stations, p[0], p[1]);
    }

    /** Stamps each station with its distance from (lat, lon) and returns them nearest-first. */
    public static List<ChargingStation> sortByNearest(List<ChargingStation> stations, double lat, double lon) {
        stations.forEach(s -> s.setDistanceKm(haversineKm(lat, lon, s.getLatitude(), s.getLongitude())));
        return stations.stream()
                .sorted(Comparator.comparingDouble(ChargingStation::getDistanceKm))
                .collect(Collectors.toList());
    }
}
