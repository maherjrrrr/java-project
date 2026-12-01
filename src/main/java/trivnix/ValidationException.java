package trivnix;

/** A rule was broken by what the person typed. The message is written in plain words and is safe to show. */
public class ValidationException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ValidationException(String message) {
        super(message);
    }
}
