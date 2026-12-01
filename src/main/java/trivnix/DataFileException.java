package trivnix;

/** A data file could not be read or written. The message is plain words; the technical detail stays in the error log. */
public class DataFileException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public DataFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
