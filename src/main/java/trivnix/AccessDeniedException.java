package trivnix;

/** The signed-in person's role does not allow this action. The message never says why or what exists. */
public class AccessDeniedException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public AccessDeniedException() {
        super("You are not allowed to do that.");
    }
}
