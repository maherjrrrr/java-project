package trivnix;

import static trivnix.TestKit.eq;
import static trivnix.TestKit.ok;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** DAT-01..05 (saving and loading) and ERR-01..03 (what the person sees when something goes wrong). */
final class DataTests {
    private DataTests() {
    }

    static void register(TestKit k) {
        k.t("DAT-01", "Every table has the same content after a restart", () -> {
            Env e = new Env();
            e.auth.createFirstAdmin("boss.admin", "Boss Admin", "Strong-Pass-2026a");
            e.partners.addAgent(e.user(Role.SALES), "Nile Star Travel", "Cairo", "0227000001", "one@example.com", "7.5");
            e.partners.addSupplier(e.user(Role.FINANCE), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            e.vouchers.create(e.user(Role.OPS), new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", 1, 1, "USD", "1500.50", "900", "Note"));
            e.acct.post(e.user(Role.FINANCE), "2026-11-20", "Capital", List.of(
                    new AccountingService.LineInput("1101", "100.25", ""), new AccountingService.LineInput("3101", "", "100.25")));
            try {
                e.auth.login("boss.admin", "Wrong-Pass-2026z");
            } catch (AuthException expected) {
                // leaves a lockout record to be saved
            }
            Env again = e.restart();
            eq(again.db.users.size(), e.db.users.size(), "users");
            eq(again.db.agents.size(), 1, "agents");
            eq(again.db.suppliers.size(), 1, "suppliers");
            eq(again.db.vouchers.size(), 1, "vouchers");
            eq(again.db.entries.size(), 1, "entries");
            eq(again.db.lockouts.size(), 1, "lockouts");
            eq(again.db.vouchers.get(0).price.toPlainString(), "1500.50", "price");
            eq(again.db.entries.get(0).lines.get(0).debit().toPlainString(), "100.25", "debit");
            eq(again.db.agents.get(0).bookings, 1, "bookings");
            eq(again.db.counters.get("voucher:HOTEL"), 1, "counter");
            return "Users " + again.db.users.size() + ", agent 1, supplier 1, voucher 1 (price 1500.50), entry 1 (100.25), 1 lockout, counters: all loaded again";
        });
        k.t("DAT-02", "The same name comes back with the backslash", () -> {
            Env e = new Env();
            String name = "Back\\slash \\n Hotel\\";
            e.partners.addSupplier(e.user(Role.FINANCE), name, "Giza\\t", "bank\\\\", "0233000003");
            Env again = e.restart();
            eq(again.db.suppliers.get(0).name, name, "name");
            eq(again.db.suppliers.get(0).address, "Giza\\t", "address");
            eq(again.db.suppliers.get(0).bankDetails, "bank\\\\", "bank");
            eq(Database.unescape(Database.escape("a\tb\nc\rd\\e")), "a\tb\nc\rd\\e", "escape round trip");
            return "Saved and loaded: " + again.db.suppliers.get(0).name;
        });
        k.t("DAT-03", "Folder rwx------ and every file rw-------", () -> {
            if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
                return "Not applicable on this system (no owner-only file modes)";
            }
            Env e = new Env();
            e.auth.createFirstAdmin("boss.admin", "Boss Admin", "Strong-Pass-2026a");
            int files = 0;
            try (Stream<Path> list = Files.list(e.dir)) {
                for (Path p : (Iterable<Path>) list::iterator) {
                    Set<PosixFilePermission> perms = Files.getPosixFilePermissions(p);
                    eq(PosixFilePermissions.toString(perms), "rw-------", p.getFileName().toString());
                    files++;
                }
            }
            eq(PosixFilePermissions.toString(Files.getPosixFilePermissions(e.dir)), "rwx------", "folder");
            ok(files >= 10, "too few files checked: " + files);
            return "Folder rwx------; " + files + " files, all rw-------";
        });
        k.t("DAT-04", "No .tmp file in the folder", () -> {
            Env e = new Env();
            e.auth.createFirstAdmin("boss.admin", "Boss Admin", "Strong-Pass-2026a");
            e.partners.addAgent(e.user(Role.SALES), "Nile Star Travel", "Cairo", "0227000001", "one@example.com", "7.5");
            List<String> names = new ArrayList<>();
            try (Stream<Path> list = Files.list(e.dir)) {
                list.forEach(p -> names.add(p.getFileName().toString()));
            }
            ok(names.stream().noneMatch(n -> n.endsWith(".tmp")), "a temporary file was left: " + names);
            return names.size() + " files in the folder, none temporary";
        });
        k.t("DAT-05", "A DataFileException with plain words; no technical detail", () -> {
            Env e = new Env();
            e.auth.createFirstAdmin("boss.admin", "Boss Admin", "Strong-Pass-2026a");
            Files.writeString(e.dir.resolve("users.tsv"), "only\ttwo\n", StandardCharsets.UTF_8);
            try {
                new Database(e.dir);
            } catch (DataFileException ex) {
                ok(ex.getMessage().contains("damaged"), "message was " + ex.getMessage());
                ok(!ex.getMessage().contains("Exception") && !ex.getMessage().contains("at trivnix"), "technical detail shown");
                return "Message: " + ex.getMessage();
            }
            throw new AssertionError("a damaged file was accepted");
        });

        k.t("ERR-01", "Output has 'reference ERR-' and no exception name; the detail is in errors.log", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            // after sign-in, a damaged voucher (no client name) appears in memory: the list screen then fails in an unplanned way
            ScreenTests.Script script = new ScreenTests.Script(ops.username, Env.PASSWORD, ScreenTests.n(Role.OPS, "List vouchers"), ScreenTests.n(Role.OPS, "Sign out"), "")
                    .before(2, () -> e.db.vouchers.add(new Voucher(1, "H-0001", "tIN-26/11/00001", Voucher.Type.HOTEL, Voucher.Direction.IN, null, 0, 0, "USD",
                            null, null, "", Voucher.Status.DRAFT, "x", Role.OPS, 0, false)))
                    .before(3, () -> e.db.vouchers.clear());     // removed again so that signing out can save normally
            String out = ScreenTests.run(e, script);
            ok(out.contains("reference ERR-"), "no reference shown:\n" + out);
            ok(!out.contains("NullPointer") && !out.contains("Exception") && !out.contains("trivnix.") && !out.contains("\tat "), "technical detail shown:\n" + out);
            String logged = Files.readString(e.dir.resolve("errors.log"));
            ok(logged.contains("NullPointerException"), "detail missing from errors.log");
            String line = out.lines().filter(l -> l.contains("reference ERR-")).findFirst().orElse("");
            return "Shown: " + line.strip() + " | detail is in errors.log only";
        });
        k.t("ERR-02", "'The selling price must be more than zero.' and nothing technical", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            String out = ScreenTests.run(e, ops.username, Env.PASSWORD, ScreenTests.n(Role.OPS, "Create a voucher"),
                    "hotel", "in", "", "", "Guest Ahmed", "EGP", "0", "/cancel", ScreenTests.n(Role.OPS, "Sign out"), "");
            ok(out.contains("The selling price must be more than zero."), "plain message missing:\n" + out);
            ok(!out.contains("Exception"), "technical word shown");
            return "Shown: The selling price must be more than zero.";
        });
        k.t("ERR-03", "Only 'You are not allowed to do that.'", () -> {
            Env e = new Env();
            User sales = e.user(Role.SALES);
            try {
                e.vouchers.list(sales);
            } catch (AccessDeniedException ex) {
                eq(ex.getMessage(), "You are not allowed to do that.", "message");
                ok(!ex.getMessage().contains("VIEW_VOUCHERS") && !ex.getMessage().toUpperCase().contains("SALES"), "message reveals the rule");
                return ex.getMessage();
            }
            throw new AssertionError("was allowed");
        });
    }
}
