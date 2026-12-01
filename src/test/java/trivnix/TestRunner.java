package trivnix;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Runs all 158 tests, prints a summary and writes docs/test-results.md.
 * Usage: java -cp out trivnix.TestRunner [results-file]
 */
public final class TestRunner {
    private TestRunner() {
    }

    public static void main(String[] args) throws IOException {
        TestKit k = new TestKit();
        AuthTests.register(k);
        PermissionTests.register(k);
        BusinessTests.register(k);
        AccountingTests.register(k);
        DataTests.register(k);
        ScreenTests.register(k);
        Env.cleanUp();

        for (String id : k.catalog.keySet()) {   // every planned test must have been run
            if (k.results.stream().noneMatch(r -> r.id().equals(id))) {
                throw new IllegalStateException("Planned test " + id + " was never run");
            }
        }
        if (k.results.size() != k.catalog.size()) {
            throw new IllegalStateException("A test ran twice or an unknown test ran: " + k.results.size() + " results for " + k.catalog.size() + " planned tests");
        }

        Map<String, int[]> groups = new LinkedHashMap<>();
        for (String g : new String[] {"Authentication", "Boundary", "Invalid input", "Permission", "Normal", "Security", "Error handling"}) {
            groups.put(g, new int[2]);
        }
        int failed = 0;
        for (TestKit.Result r : k.results) {
            int[] c = groups.get(r.group());
            c[0]++;
            if (r.pass()) {
                c[1]++;
            } else {
                failed++;
                System.out.println("FAIL " + r.id() + " - " + r.what() + "\n     " + r.actual());
            }
        }
        System.out.println();
        System.out.printf("%-16s %5s %7s %7s%n", "Group", "Run", "Passed", "Failed");
        for (Map.Entry<String, int[]> g : groups.entrySet()) {
            System.out.printf("%-16s %5d %7d %7d%n", g.getKey(), g.getValue()[0], g.getValue()[1], g.getValue()[0] - g.getValue()[1]);
        }
        System.out.printf("%-16s %5d %7d %7d%n", "Total", k.results.size(), k.results.size() - failed, failed);

        Path file = Path.of(args.length > 0 ? args[0] : "docs/test-results.md");
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        Files.writeString(file, markdown(k, groups, failed), StandardCharsets.UTF_8);
        System.out.println("Results written to " + file);
        System.exit(failed == 0 ? 0 : 1);
    }

    private static String cell(String s) {
        return s.replace("|", "\\|").replace("\n", " ");
    }

    private static String markdown(TestKit k, Map<String, int[]> groups, int failed) {
        StringBuilder b = new StringBuilder();
        b.append("# Test results\n\n");
        b.append("Run on ").append(LocalDate.now()).append(" with `./build.sh test`. All tests use a temporary data folder and demo data only.\n");
        b.append("Each test states what should happen before it runs (**Expected**); **Actual** is what the program really did.\n\n");
        b.append("**").append(k.results.size() - failed).append(" passed, ").append(failed).append(" failed, out of ").append(k.results.size()).append(".**\n\n");
        b.append("| Test group | Run | Passed | Failed |\n| --- | --- | --- | --- |\n");
        for (Map.Entry<String, int[]> g : groups.entrySet()) {
            b.append("| ").append(g.getKey()).append(" | ").append(g.getValue()[0]).append(" | ").append(g.getValue()[1]).append(" | ")
                    .append(g.getValue()[0] - g.getValue()[1]).append(" |\n");
        }
        b.append("| **Total** | ").append(k.results.size()).append(" | ").append(k.results.size() - failed).append(" | ").append(failed).append(" |\n\n");
        b.append("## Every test\n\n| Test ID | Group | What was tested | Expected | Actual | Result |\n| --- | --- | --- | --- | --- | --- |\n");
        for (TestKit.Result r : k.results) {
            b.append("| ").append(r.id()).append(" | ").append(r.group()).append(" | ").append(cell(r.what())).append(" | ")
                    .append(cell(r.expected())).append(" | ").append(cell(r.actual())).append(" | ").append(r.pass() ? "PASS" : "**FAIL**").append(" |\n");
        }
        return b.toString();
    }
}
