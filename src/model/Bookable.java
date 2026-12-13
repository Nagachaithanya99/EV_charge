package model;

/** Something a user can reserve for a time slot (e.g. a charging port). */
public interface Bookable {
    /** @return true if the resource is currently open for new reservations. */
    boolean isBookable();

    /** @return true if the resource can physically serve the given vehicle connector. */
    boolean isCompatibleWith(String vehicleConnector);
}
