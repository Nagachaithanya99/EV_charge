package exception;

/** Thrown when the booking start/end time or duration is invalid. */
public class InvalidTimeRangeException extends Exception {
    private static final long serialVersionUID = 1L;

    public InvalidTimeRangeException(String message) {
        super(message);
    }
}
