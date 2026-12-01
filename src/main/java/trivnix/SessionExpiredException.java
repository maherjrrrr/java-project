package trivnix;

/** 10 minutes passed without typing: the person is signed out. */
public class SessionExpiredException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public SessionExpiredException() {
        super("Signed out after 10 minutes without typing.");
    }
}
