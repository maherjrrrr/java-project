package trivnix;

/** Sign-in failed. One message is used for every kind of failure so nobody can learn which usernames exist. */
public class AuthException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public AuthException(String message) {
        super(message);
    }
}
