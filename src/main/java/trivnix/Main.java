package trivnix;

import java.nio.file.Path;
import java.time.Clock;

/** Start here. Options: --data FOLDER (where the files are kept, default ./data) and --demo (fill an empty folder with made-up demo data). */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        Path folder = Path.of("data");
        boolean demo = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--data") && i + 1 < args.length) {
                folder = Path.of(args[++i]);
            } else if (args[i].equals("--demo")) {
                demo = true;
            } else {
                System.out.println("Usage: java trivnix.Main [--data FOLDER] [--demo]");
                return;
            }
        }
        try {
            Database db = new Database(folder);
            if (demo) {
                DemoData.seed(db, Clock.systemUTC(), System.out);
            }
            new App(db, new Console(System.in, System.out), Clock.systemUTC()).run();
        } catch (DataFileException e) {
            System.out.println(e.getMessage());
            System.exit(1);
        }
    }
}
