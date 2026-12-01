package trivnix;

import static trivnix.TestKit.eq;
import static trivnix.TestKit.ok;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** UI-01..16: the real screens, driven by typed lines (a script instead of a keyboard). */
final class ScreenTests {
    private static final String GOOD = "Strong-Pass-2026a";

    private ScreenTests() {
    }

    /** Lines typed one by one. An action can run just before a given line is delivered (used to move the clock). */
    static final class Script implements Console.LineSource {
        private final String[] lines;
        private final Map<Integer, Runnable> before = new HashMap<>();
        private int next;

        Script(String... lines) {
            this.lines = lines;
        }

        Script before(int index, Runnable action) {
            before.put(index, action);
            return this;
        }

        @Override
        public String readLine() {
            Runnable r = before.get(next);
            if (r != null) {
                r.run();
            }
            return next < lines.length ? lines[next++] : null;
        }
    }

    static String run(Env e, String... lines) {
        return run(e, new Script(lines));
    }

    static String run(Env e, Script script) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        new App(e.db, new Console(script, out), e.clock).run();
        return bytes.toString(StandardCharsets.UTF_8);
    }

    /** The menu number of an item for a role, as text to type. */
    static String n(Role role, String label) {
        int i = App.menuLabels(role).indexOf(label);
        if (i < 0) {
            throw new AssertionError(role + " has no menu item '" + label + "'");
        }
        return String.valueOf(i + 1);
    }

    private static int count(String text, String part) {
        int c = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            c++;
        }
        return c;
    }

    static void register(TestKit k) {
        k.t("UI-01", "Setup, sign-in and sign-out all work through the screen", () -> {
            Env e = new Env();
            String out = run(e, "boss.admin", "Boss Admin", GOOD, GOOD, "boss.admin", GOOD, n(Role.ADMIN, "Sign out"), "");
            ok(out.contains("First start"), "setup not offered");
            ok(out.contains("The administrator was created"), "no creation message");
            ok(out.contains("Main menu: Boss Admin (Admin)"), "no menu");
            ok(out.contains("Signed out."), "no sign-out message");
            eq(e.db.users.size(), 1, "users");
            return "Setup offered, administrator created, menu shown, signed out";
        });
        k.t("UI-02", "Each mistake is refused with a message; the right answers are accepted", () -> {
            Env e = new Env();
            String out = run(e, "boss.admin", "Boss Admin", "short", GOOD, "Different-Pass-1", "boss.admin", "Boss Admin", GOOD, GOOD, "");
            ok(out.contains("A password must have 12 to 128 characters."), "weak password not refused");
            ok(out.contains("The two passwords are different."), "mismatch not refused");
            ok(out.contains("The administrator was created"), "final answers not accepted");
            return "Weak password refused; different repeat refused; then accepted";
        });
        k.t("UI-03", "'Wrong username or password.' is shown", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String out = run(e, u.username, "Wrong-Pass-2026z", "");
            ok(out.contains("Wrong username or password."), "no generic message:\n" + out);
            return "Shown: Wrong username or password.";
        });
        k.t("UI-04", "The lock message appears, and again for the right password", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String out = run(e, u.username, "Wrong-Pass-2026z", u.username, "Wrong-Pass-2026z", u.username, "Wrong-Pass-2026z",
                    u.username, "Wrong-Pass-2026z", u.username, "Wrong-Pass-2026z", u.username, Env.PASSWORD, "");
            eq(count(out, "Wrong username or password."), 4, "wrong-password messages");
            eq(count(out, "Too many wrong attempts. Try again in 15 minutes."), 2, "lock messages");
            ok(!out.contains("Main menu"), "the menu appeared for a locked user");
            return "4 generic messages, then the lock message twice (5th wrong and the right password)";
        });
        k.t("UI-05", "Each is refused with 'Choose a number from the menu.' and the menu is shown again", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String out = run(e, u.username, Env.PASSWORD, "abc", "99", "0", "", "-1", n(Role.OPS, "Sign out"), "");
            eq(count(out, "Choose a number from the menu."), 5, "refusals");
            eq(count(out, "--- Main menu"), 6, "menus shown");
            return "5 bad choices refused; the menu was shown 6 times";
        });
        k.t("UI-06", "4 refusals, then the voucher is saved", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String out = run(e, u.username, Env.PASSWORD, n(Role.OPS, "Create a voucher"),
                    "hotel", "in", "", "", "Guest Ahmed", "EGP", "-5", "1,5", "abc", "1.234", "1500.50", "900", "", n(Role.OPS, "Sign out"), "");
            eq(count(out, "The selling price must be a number such as 1500 or 1500.50"), 4, "refusals");
            ok(out.contains("Saved voucher H-0001, file no. tIN-26/11/00001, status DRAFT."), "not saved:\n" + out);
            return "-5, 1,5, abc and 1.234 refused; then: Saved voucher H-0001, file no. tIN-26/11/00001, status DRAFT.";
        });
        k.t("UI-07", "'Cancelled.' and the menu; nothing saved", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String out = run(e, u.username, Env.PASSWORD, n(Role.OPS, "Create a voucher"), "hotel", "/cancel", n(Role.OPS, "Sign out"), "");
            ok(out.contains("Cancelled."), "no cancel message");
            eq(count(out, "--- Main menu"), 2, "menus shown");
            eq(e.db.vouchers.size(), 0, "vouchers saved");
            return "Cancelled. The menu came back; vouchers saved: 0";
        });
        k.t("UI-08", "Bad code, bad side, unbalanced finish refused; the balanced entry is saved as entry 1", () -> {
            Env e = new Env();
            User u = e.user(Role.FINANCE);
            String post = n(Role.FINANCE, "Post a journal entry");
            String out = run(e, u.username, Env.PASSWORD, post, "2026-11-20", "Test sale",
                    "9999", "1201", "X", "D", "100", "4101", "C", "90", "",
                    post, "2026-11-20", "Test sale", "1201", "D", "100", "4101", "C", "100", "",
                    n(Role.FINANCE, "Sign out"), "");
            ok(out.contains("There is no account with that code."), "bad code not refused");
            ok(out.contains("Type D or C."), "bad side not refused");
            ok(out.contains("The entry does not balance: debit 100.00, credit 90.00."), "unbalanced not refused:\n" + out);
            ok(out.contains("Entry 1 was saved."), "balanced entry not saved");
            eq(e.db.entries.size(), 1, "entries");
            return "Refused: bad code, bad side, unbalanced (100.00 vs 90.00). Saved: Entry 1";
        });
        k.t("UI-09", "Only agent and password items", () -> {
            Env e = new Env();
            User u = e.user(Role.SALES);
            String out = run(e, u.username, Env.PASSWORD, n(Role.SALES, "Sign out"), "");
            ok(out.contains("Add an agent") && out.contains("List agents") && out.contains("Log a visit to an agent") && out.contains("Change my password"), "agent items missing");
            for (String banned : new String[] {"voucher", "Voucher", "supplier", "Supplier", "journal", "Trial balance", "Ledger", "Create a user", "activity log"}) {
                ok(!out.contains(banned), "found '" + banned + "'");
            }
            return "Menu: " + String.join(" | ", App.menuLabels(Role.SALES));
        });
        k.t("UI-10", "Voucher items only", () -> {
            Env e = new Env();
            User u = e.user(Role.TRAFFIC_STAFF);
            e.hotel(e.user(Role.OPS), "Guest Ahmed", "1500.50", "900");
            String out = run(e, u.username, Env.PASSWORD, n(Role.TRAFFIC_STAFF, "List vouchers"), n(Role.TRAFFIC_STAFF, "Sign out"), "");
            ok(out.contains("Guest Ahmed") && !out.contains("1500") && !out.contains("900"), "the voucher list showed a price or cost:\n" + out);
            ok(out.contains("Create a voucher") && out.contains("List vouchers"), "voucher items missing");
            for (String banned : new String[] {"journal", "Trial balance", "Ledger", "supplier", "Supplier", "agent", "Agent", "Add the price"}) {
                ok(!out.contains(banned), "found '" + banned + "'");
            }
            return "Menu: " + String.join(" | ", App.menuLabels(Role.TRAFFIC_STAFF));
        });
        k.t("UI-11", "The change is asked first; the menu comes after 'Password changed.'", () -> {
            Env e = new Env();
            e.users.create(e.user(Role.ADMIN), "new.hire", "New Hire", Role.OPS, "Temporary-Pass-2026c");
            String out = run(e, "new.hire", "Temporary-Pass-2026c", "Temporary-Pass-2026c", "Chosen-Pass-2026d", "Chosen-Pass-2026d",
                    n(Role.OPS, "Sign out"), "");
            int changed = out.indexOf("Password changed.");
            int menu = out.indexOf("--- Main menu");
            ok(changed > 0 && menu > changed, "the menu came before the password change:\n" + out);
            return "Order: forced change, 'Password changed.', then the menu";
        });
        k.t("UI-12", "The program prints 'Input ended' and returns normally", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String out = run(e, u.username, Env.PASSWORD, n(Role.OPS, "Create a voucher"));   // the input ends at the first question
            ok(out.contains("Input ended. Goodbye."), "no clean closing:\n" + out);
            ok(!out.contains("Exception"), "an exception was shown");
            eq(e.db.vouchers.size(), 0, "vouchers saved");
            return "Closed cleanly: Input ended. Goodbye.";
        });
        k.t("UI-13", "The tree with totals, then 'The books balance.'", () -> {
            Env e = new Env();
            e.acct.post(e.user(Role.FINANCE), "2026-11-02", "Capital", List.of(
                    new AccountingService.LineInput("1102", "5000", ""), new AccountingService.LineInput("3101", "", "5000")));
            String out = run(e, e.user(Role.FINANCE).username, Env.PASSWORD, n(Role.FINANCE, "Trial balance"), "", "", n(Role.FINANCE, "Sign out"), "");
            ok(out.contains("1 Assets") && out.contains("  11 Cash and bank") && out.contains("    1102 Bank account"), "tree not printed:\n" + out);
            ok(out.contains("5000.00"), "totals missing");
            ok(out.contains("The books balance."), "no balance statement");
            return "Tree printed with levels; total 5000.00 each side; 'The books balance.'";
        });
        k.t("UI-14", "Every one of the " + Action_COUNT() + " items is in the administrator's menu", () -> {
            Env e = new Env();
            User u = e.user(Role.ADMIN);
            String out = run(e, u.username, Env.PASSWORD, n(Role.ADMIN, "Sign out"), "");
            for (String label : App.menuLabels(Role.ADMIN)) {
                ok(out.contains(label), "missing: " + label);
            }
            return App.menuLabels(Role.ADMIN).size() + " items shown, including 'Create a user', 'Read the activity log', 'Trial balance', 'Create a voucher'";
        });
        k.t("UI-15", "Signed out with a message; the next menu choice is not run", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            Script script = new Script(u.username, Env.PASSWORD, n(Role.OPS, "List agents"), "")
                    .before(2, () -> e.clock.plus(Duration.ofMinutes(11)));
            String out = run(e, script);
            ok(out.contains("You were signed out after 10 minutes without typing."), "no sign-out message:\n" + out);
            ok(!out.contains("Name") || !out.contains("Bookings"), "the command ran after the timeout");
            return "11 minutes without typing: 'You were signed out after 10 minutes without typing.' and the command did not run";
        });
        k.t("UI-16", "The 10th failure closes the program", () -> {
            Env e = new Env();
            e.user(Role.OPS);     // there is a user, so no setup screen
            List<String> lines = new java.util.ArrayList<>();
            for (int i = 0; i < 12; i++) {
                lines.add("nobody." + i);
                lines.add("Wrong-Pass-2026z");
            }
            String out = run(e, lines.toArray(new String[0]));
            ok(out.contains("Too many failed sign-ins in this run. The program will close."), "program did not close:\n" + out);
            eq(count(out, "Username (leave empty to exit):"), 10, "prompts before closing");
            return "Closed after the 10th failed sign-in (10 sign-in prompts shown)";
        });
    }

    private static int Action_COUNT() {
        return App.menuLabels(Role.ADMIN).size();
    }
}
