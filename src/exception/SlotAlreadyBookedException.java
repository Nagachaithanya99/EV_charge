package exception;

/** Thrown when the requested time interval overlaps an existing booking. */
public class SlotAlreadyBookedException extends Exception {
    private static final long serialVersionUID = 1L;

    public SlotAlreadyBookedException(String message) {
        super(message);
    }
}
