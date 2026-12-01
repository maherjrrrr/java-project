package trivnix;

/** The input ended in the middle of a question (for example Ctrl+D): the program closes cleanly. */
public class InputEndedException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public InputEndedException() {
        super("Input ended.");
    }
}
