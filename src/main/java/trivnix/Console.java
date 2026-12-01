package trivnix;

import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.function.Function;

/** Everything typed and shown goes through here. Every question asks again until the answer is valid. */
public final class Console {
    /** Where lines come from. The real program uses a Scanner on the keyboard; the tests use a script. */
    public interface LineSource {
        String readLine();   // null when the input has ended
    }

    private final LineSource source;
    private final PrintStream out;
    private final boolean keyboard;
    private Runnable afterRead = () -> { };

    public Console(InputStream in, PrintStream out) {
        Scanner scanner = new Scanner(in, StandardCharsets.UTF_8);
        this.source = () -> scanner.hasNextLine() ? scanner.nextLine() : null;
        this.out = out;
        this.keyboard = in == System.in;
    }

    public Console(LineSource source, PrintStream out) {
        this.source = source;
        this.out = out;
        this.keyboard = false;
    }

    /** Called after every line is read (used for the 10-minute idle sign-out). */
    public void setAfterRead(Runnable afterRead) {
        this.afterRead = afterRead;
    }

    public void say(String text) {
        out.println(text);
    }

    /** One line. Typing /cancel at any question goes back to the menu. */
    public String ask(String prompt) {
        String line = askRaw(prompt);
        if (line.strip().equalsIgnoreCase("/cancel")) {
            throw new CancelledException();
        }
        return line;
    }

    /** One line, where /cancel is just text (the menu and the sign-in screen). */
    public String askRaw(String prompt) {
        out.print(prompt + " ");
        out.flush();
        String line = source.readLine();
        if (line == null) {
            out.println();
            throw new InputEndedException();
        }
        afterRead.run();
        return line;
    }

    /** The password is not shown while typing when the program runs in a real terminal. */
    public String askPassword(String prompt) {
        java.io.Console terminal = System.console();
        if (keyboard && terminal != null) {
            out.print(prompt + " ");
            out.flush();
            char[] chars = terminal.readPassword();
            if (chars == null) {
                throw new InputEndedException();
            }
            String password = new String(chars);
            java.util.Arrays.fill(chars, ' ');
            afterRead.run();
            return password;
        }
        return ask(prompt);
    }

    /** Asks again until parse() accepts the answer. parse() throws ValidationException with a plain message when it does not. */
    public <T> T askValid(String prompt, Function<String, T> parse) {
        while (true) {
            String line = ask(prompt);
            try {
                return parse.apply(line);
            } catch (ValidationException e) {
                say("  " + e.getMessage());
            }
        }
    }

    /** Like askValid, but for passwords. */
    public <T> T askPasswordValid(String prompt, Function<String, T> parse) {
        while (true) {
            String line = askPassword(prompt);
            try {
                return parse.apply(line);
            } catch (ValidationException e) {
                say("  " + e.getMessage());
            }
        }
    }
}
