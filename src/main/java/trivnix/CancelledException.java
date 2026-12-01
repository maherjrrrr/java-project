package trivnix;

/** The person typed /cancel at a question: go back to the menu. */
public class CancelledException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public CancelledException() {
        super("Cancelled.");
    }
}
