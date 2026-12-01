package trivnix;

/** The username is locked after too many wrong passwords. */
public class LockedException extends AuthException {
    private static final long serialVersionUID = 1L;

    public LockedException(int minutes) {
        super("Too many wrong attempts. Try again in " + minutes + (minutes == 1 ? " minute." : " minutes."));
    }
}
