package exception;

/** Thrown when the station or port is under maintenance. */
public class StationMaintenanceException extends Exception {
    private static final long serialVersionUID = 1L;

    public StationMaintenanceException(String message) {
        super(message);
    }
}
