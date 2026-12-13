package exception;

/** Thrown when the vehicle connector does not match the charging port. */
public class IncompatibleConnectorException extends Exception {
    private static final long serialVersionUID = 1L;

    public IncompatibleConnectorException(String message) {
        super(message);
    }
}
