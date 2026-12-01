import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * Build tool that works the same on Windows, macOS and Linux (it needs a JDK, version 17 or newer, and nothing else).
 *
 *   java Build.java            compile the program into ./out
 *   java Build.java test       compile, run all 158 tests, write docs/test-results.md
 *   java Build.java run        compile and start the program (more options are passed on, e.g. --demo)
 *   java Build.java clean      delete ./out
 *
 * build.sh and build.bat only call this file. Run it from the project folder (the one that has the src folder).
 */
public class Build {
    private static final Path ROOT = Path.of("").toAbsolutePath();
    private static final Path OUT = ROOT.resolve("out");

    public static void main(String[] args) throws Exception {
        if (!Files.isDirectory(ROOT.resolve("src").resolve("main"))) {
            fail("Run this from the project folder (the one that contains the src folder). Now in: " + ROOT);
        }
        String command = args.length == 0 ? "build" : args[0];
        switch (command) {
            case "build" -> {
                compile("main", false);
                System.out.println("Built into " + OUT);
            }
            case "test" -> {
                compile("main", false);
                compile("test", true);
                System.exit(launch("trivnix.TestRunner", List.of(Path.of("docs", "test-results.md").toString())));
            }
            case "run" -> {
                compile("main", false);
                System.exit(launch("trivnix.Main", List.of(args).subList(1, args.length)));
            }
            case "clean" -> {
                delete(OUT);
                System.out.println("Deleted " + OUT);
            }
            default -> fail("Unknown option '" + command + "'. Use: build | test | run | clean");
        }
    }

    /** Compiles src/<part>/java into ./out. The tests are compiled against the already compiled program. */
    private static void compile(String part, boolean withOutOnClasspath) throws IOException {
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) {
            fail("No Java compiler found. Install a JDK (not only a JRE), version 17 or newer.");
        }
        List<String> options = new ArrayList<>(List.of("-Xlint:all", "-d", OUT.toString()));
        if (withOutOnClasspath) {
            options.addAll(List.of("-cp", OUT.toString()));
        }
        Files.createDirectories(OUT);
        try (Stream<Path> files = Files.walk(ROOT.resolve("src").resolve(part).resolve("java"))) {
            files.filter(p -> p.toString().endsWith(".java")).sorted().forEach(p -> options.add(p.toString()));
        }
        if (javac.run(null, null, null, options.toArray(new String[0])) != 0) {
            fail("The program did not compile (see the messages above).");
        }
    }

    /** Starts the compiled program in a new Java process that shares this terminal, and returns its exit code. */
    private static int launch(String mainClass, List<String> programArgs) throws IOException, InterruptedException {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path java = Files.exists(bin.resolve("java.exe")) ? bin.resolve("java.exe") : bin.resolve("java");
        List<String> command = new ArrayList<>(List.of(java.toString(), "-cp", OUT.toString(), mainClass));
        command.addAll(programArgs);
        return new ProcessBuilder(command).directory(ROOT.toFile()).inheritIO().start().waitFor();
    }

    private static void delete(Path folder) throws IOException {
        if (Files.exists(folder)) {
            try (Stream<Path> walk = Files.walk(folder)) {
                for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                    Files.delete(p);
                }
            }
        }
    }

    private static void fail(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
