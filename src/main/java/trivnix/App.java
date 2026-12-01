package trivnix;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The screens: sign in, a menu made for the person's role, and one method per menu item. */
public final class App {
    private static final int MAX_FAILED_SIGN_INS = 10;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.of("Africa/Cairo"));

    /** One menu item. A null permission means everybody gets it. */
    private enum Action {
        CREATE_VOUCHER("Create a voucher", Permission.CREATE_VOUCHER),
        LIST_VOUCHERS("List vouchers", Permission.VIEW_VOUCHERS),
        SUBMIT_VOUCHER("Send my draft voucher for approval", Permission.CREATE_VOUCHER),
        PRICE_VOUCHER("Add the price and cost to a voucher", Permission.SEE_PRICES),
        APPROVE_VOUCHER("Approve a voucher", Permission.APPROVE_VOUCHER),
        DELETE_VOUCHER("Delete a voucher", Permission.DELETE_VOUCHER),
        RESTORE_VOUCHER("Restore a deleted voucher", Permission.RESTORE_VOUCHER),
        ADD_SUPPLIER("Add a supplier", Permission.ADD_SUPPLIER),
        EDIT_SUPPLIER("Edit a supplier", Permission.ADD_SUPPLIER),
        LIST_SUPPLIERS("List suppliers", Permission.VIEW_SUPPLIERS),
        DECIDE_SUPPLIER("Approve or reject a supplier", Permission.APPROVE_SUPPLIER),
        ADD_AGENT("Add an agent", Permission.ADD_AGENT),
        LIST_AGENTS("List agents", Permission.VIEW_AGENTS),
        LOG_VISIT("Log a visit to an agent", Permission.LOG_VISIT),
        POST_ENTRY("Post a journal entry", Permission.POST_ENTRY),
        ADD_ACCOUNT("Add an account to the chart", Permission.MANAGE_ACCOUNTS),
        TRIAL_BALANCE("Trial balance", Permission.VIEW_REPORTS),
        LEDGER("Ledger of one account", Permission.VIEW_REPORTS),
        CREATE_USER("Create a user", Permission.MANAGE_USERS),
        MANAGE_USER("Disable, enable or change the role of a user", Permission.MANAGE_USERS),
        RESET_LOCK("Remove a sign-in lock", Permission.MANAGE_USERS),
        VIEW_LOG("Read the activity log", Permission.VIEW_LOG),
        CHANGE_PASSWORD("Change my password", null),
        SIGN_OUT("Sign out", null);

        final String label;
        final Permission permission;

        Action(String label, Permission permission) {
            this.label = label;
            this.permission = permission;
        }
    }

    private final Console con;
    private final Clock clock;
    private final Context ctx;
    private final AuthService auth;
    private final UserService users;
    private final PartnerService partners;
    private final VoucherService vouchers;
    private final AccountingService accounting;
    private Session session;

    public App(Database db, Console con, Clock clock) {
        this.con = con;
        this.clock = clock;
        this.ctx = new Context(db, clock);
        this.auth = new AuthService(ctx);
        this.users = new UserService(ctx);
        this.partners = new PartnerService(ctx);
        this.vouchers = new VoucherService(ctx, partners);
        this.accounting = new AccountingService(ctx);
    }

    /** The whole program. Returns when the person leaves, or when the input ends. */
    public void run() {
        con.setAfterRead(() -> {
            if (session != null) {
                if (session.expired(clock.millis())) {
                    throw new SessionExpiredException();
                }
                session.touch(clock.millis());
            }
        });
        try {
            con.say("=== Trivnix ERP ===");
            if (auth.needsSetup()) {
                setup();
            }
            int failures = 0;
            while (true) {
                session = null;
                String username = con.askRaw("Username (leave empty to exit):");
                if (username.isBlank()) {
                    con.say("Goodbye.");
                    return;
                }
                String password = con.askPassword("Password:");
                try {
                    session = auth.login(username, password);
                } catch (AuthException | ValidationException e) {
                    con.say(e.getMessage());
                    if (e instanceof AuthException && ++failures >= MAX_FAILED_SIGN_INS) {
                        con.say("Too many failed sign-ins in this run. The program will close.");
                        return;
                    }
                    continue;
                } catch (DataFileException e) {
                    con.say(e.getMessage());
                    continue;
                }
                try {
                    if (session.user.mustChangePassword) {
                        forcePasswordChange();
                    }
                    if (session.user.mustChangePassword) {
                        con.say("You must choose a new password before you continue.");
                        continue;
                    }
                    menu();
                } catch (SessionExpiredException e) {
                    con.say("You were signed out after 10 minutes without typing.");
                }
            }
        } catch (InputEndedException e) {
            con.say("Input ended. Goodbye.");
        }
    }

    // ---------- first start ----------

    private void setup() {
        con.say("First start: there are no users yet. Create the administrator.");
        while (true) {
            try {
                String username = con.askValid("Administrator username:", Validator::username);
                String name = con.askValid("Full name:", Validator::personName);
                String pw = con.askPasswordValid("Password (12 or more characters, with a letter and a digit):", p -> {
                    Validator.password(p, username);
                    return p;
                });
                String again = con.askPassword("Repeat the password:");
                if (!pw.equals(again)) {
                    con.say("  The two passwords are different. Try again.");
                    continue;
                }
                auth.createFirstAdmin(username, name, pw);
                con.say("The administrator was created. Please sign in.");
                return;
            } catch (CancelledException e) {
                con.say("The administrator is needed before the program can be used.");
            } catch (ValidationException e) {
                con.say("  " + e.getMessage());
            }
        }
    }

    private void forcePasswordChange() {
        con.say("Your password was set by the administrator. Choose a new one now.");
        while (session.user.mustChangePassword) {
            try {
                String current = con.askPassword("Current password:");
                String next = con.askPasswordValid("New password (12 or more characters, with a letter and a digit):", p -> {
                    Validator.password(p, session.user.username);
                    return p;
                });
                String again = con.askPassword("Repeat the new password:");
                if (!next.equals(again)) {
                    con.say("  The two passwords are different. Try again.");
                    continue;
                }
                auth.changePassword(session.user, current, next);
                con.say("Password changed.");
            } catch (CancelledException e) {
                return;
            } catch (ValidationException e) {
                con.say("  " + e.getMessage());
            }
        }
    }

    // ---------- the menu ----------

    /** The menu text a role sees, in order. Used by the tests to find menu numbers. */
    static List<String> menuLabels(Role role) {
        List<String> labels = new ArrayList<>();
        for (Action a : Action.values()) {
            if (shown(a, role)) {
                labels.add(a.label);
            }
        }
        return labels;
    }

    /** Is this menu item shown to this role? Adding prices needs both seeing prices and creating vouchers. */
    private static boolean shown(Action a, Role role) {
        boolean allowed = a.permission == null || role.can(a.permission);
        return a == Action.PRICE_VOUCHER ? allowed && role.can(Permission.CREATE_VOUCHER) : allowed;
    }

    private List<Action> menuFor(User user) {
        List<Action> items = new ArrayList<>();
        for (Action a : Action.values()) {
            if (shown(a, user.role)) {
                items.add(a);
            }
        }
        return items;
    }

    private void menu() {
        User user = session.user;
        while (true) {
            List<Action> items = menuFor(user);
            con.say("");
            con.say("--- Main menu: " + user.fullName + " (" + user.role.label() + ") ---");
            for (int i = 0; i < items.size(); i++) {
                con.say((i + 1) + ") " + items.get(i).label);
            }
            String choice = con.askRaw("Choose a number:").strip();
            int n;
            try {
                n = Integer.parseInt(choice);
            } catch (NumberFormatException e) {
                n = -1;
            }
            if (n < 1 || n > items.size()) {
                con.say("Choose a number from the menu.");
                continue;
            }
            Action action = items.get(n - 1);
            if (action == Action.SIGN_OUT) {
                ctx.record(user.username, "LOGOUT", "");
                ctx.db.save();
                con.say("Signed out.");
                return;
            }
            guard(() -> perform(action));
        }
    }

    /** Runs one menu item. Whatever goes wrong, the person gets a short plain message, never technical details. */
    private void guard(Runnable work) {
        try {
            work.run();
        } catch (CancelledException e) {
            con.say("Cancelled.");
        } catch (ValidationException e) {
            con.say("  " + e.getMessage());
        } catch (AccessDeniedException e) {
            con.say("You are not allowed to do that.");
        } catch (DataFileException e) {
            con.say(e.getMessage());
        } catch (InputEndedException | SessionExpiredException e) {
            throw e;
        } catch (RuntimeException e) {
            String reference = "ERR-" + String.format("%06X", new SecureRandom().nextInt(0x1000000));
            ctx.db.logError(reference, e);
            con.say("Something went wrong (reference " + reference + "). Tell the administrator the reference.");
        }
    }

    private void perform(Action action) {
        User user = session.user;
        switch (action) {
            case CREATE_VOUCHER -> createVoucher(user);
            case LIST_VOUCHERS -> listVouchers(user);
            case SUBMIT_VOUCHER -> {
                vouchers.submit(user, con.ask("Voucher number (for example H-0001):"));
                con.say("Sent for approval.");
            }
            case PRICE_VOUCHER -> {
                String number = con.ask("Voucher number:");
                String price = con.askValid("Selling price:", s -> validMoney(s, "selling price", false));
                String cost = con.askValid("Supplier cost (net):", s -> validMoney(s, "supplier cost", true));
                vouchers.setPrices(user, number, price, cost);
                con.say("Prices saved.");
            }
            case APPROVE_VOUCHER -> {
                vouchers.approve(user, con.ask("Voucher number:"));
                con.say("Voucher approved.");
            }
            case DELETE_VOUCHER -> {
                vouchers.delete(user, con.ask("Voucher number:"));
                con.say("Voucher deleted (an administrator can restore it).");
            }
            case RESTORE_VOUCHER -> {
                for (Voucher v : vouchers.listDeleted(user)) {
                    con.say("  " + v.number + "  " + v.client);
                }
                vouchers.restore(user, con.ask("Voucher number to restore:"));
                con.say("Voucher restored.");
            }
            case ADD_SUPPLIER -> addSupplier(user);
            case EDIT_SUPPLIER -> editSupplier(user);
            case LIST_SUPPLIERS -> listSuppliers(user);
            case DECIDE_SUPPLIER -> decideSupplier(user);
            case ADD_AGENT -> addAgent(user);
            case LIST_AGENTS -> listAgents(user);
            case LOG_VISIT -> {
                partners.logVisit(user, con.askValid("Agent number:", this::toInt));
                con.say("Visit logged.");
            }
            case POST_ENTRY -> postEntry(user);
            case ADD_ACCOUNT -> addAccount(user);
            case TRIAL_BALANCE -> trialBalance(user);
            case LEDGER -> ledger(user);
            case CREATE_USER -> createUser(user);
            case MANAGE_USER -> manageUser(user);
            case RESET_LOCK -> {
                auth.resetLock(user, con.ask("Username:"));
                con.say("The lock was removed.");
            }
            case VIEW_LOG -> viewLog(user);
            case CHANGE_PASSWORD -> changePassword(user);
            case SIGN_OUT -> { /* handled by the menu */ }
        }
    }

    // ---------- vouchers ----------

    private void createVoucher(User user) {
        Set<Voucher.Type> allowed = user.role.voucherTypes();
        Voucher.Type type = allowed.iterator().next();
        if (allowed.size() > 1) {
            type = con.askValid("Type (" + joinNames(allowed) + "):", s -> {
                Voucher.Type t = parseEnum(Voucher.Type.class, s, "a type");
                if (!allowed.contains(t)) {
                    throw new ValidationException("Choose one of: " + joinNames(allowed) + ".");
                }
                return t;
            });
        }
        Voucher.Direction direction = con.askValid("Direction (IN or OUT):", s -> parseEnum(Voucher.Direction.class, s, "IN or OUT"));
        int agentId = 0;
        if (user.role.can(Permission.VIEW_AGENTS)) {
            agentId = con.askValid("Agent number (leave empty for none):", this::toOptionalInt);
        }
        int supplierId = 0;
        if (user.role.can(Permission.VIEW_SUPPLIERS)) {
            supplierId = con.askValid("Supplier number, approved suppliers only (leave empty for none):", this::toOptionalInt);
        }
        String client = con.askValid("Client or guest name:", s -> Validator.text(s, "The client name", 2, 80));
        String currency = "";
        String price = "";
        String cost = "";
        if (!user.role.isTraffic()) {
            currency = con.askValid("Currency (" + String.join(", ", Validator.CURRENCIES) + "):", Validator::currency);
            price = con.askValid("Selling price:", s -> validMoney(s, "selling price", false));
            cost = con.askValid("Supplier cost (net):", s -> validMoney(s, "supplier cost", true));
        }
        String notes = con.askValid("Notes (optional):", s -> Validator.text(s, "The notes", 0, 300));
        Voucher v = vouchers.create(user, new VoucherService.Request(type, direction, client, agentId, supplierId, currency, price, cost, notes));
        con.say("Saved voucher " + v.number + ", file no. " + v.fileNumber + ", status " + v.status + ".");
    }

    private void listVouchers(User user) {
        List<Voucher> list = vouchers.list(user);
        if (list.isEmpty()) {
            con.say("There are no vouchers.");
            return;
        }
        con.say(String.format("%-8s %-16s %-10s %-22s %-10s %12s %12s", "Number", "File no.", "Status", "Client", "Currency", "Price", "Cost"));
        for (Voucher v : list) {
            con.say(String.format("%-8s %-16s %-10s %-22s %-10s %12s %12s", v.number, v.fileNumber, v.status, shorten(v.client, 22),
                    v.currency, money(v.price), money(v.cost)));
        }
    }

    // ---------- suppliers and agents ----------

    private void addSupplier(User user) {
        String name = con.askValid("Supplier name:", s -> Validator.text(s, "The supplier name", 2, 80));
        String address = con.askValid("Address:", s -> Validator.text(s, "The address", 0, 200));
        String bank = con.askValid("Bank details:", s -> Validator.text(s, "The bank details", 0, 200));
        String phone = con.askValid("Phone (digits only):", Validator::phone);
        Supplier s = partners.addSupplier(user, name, address, bank, phone);
        con.say("Supplier saved with number " + s.id + ", status " + s.status + ".");
    }

    private void editSupplier(User user) {
        int id = con.askValid("Supplier number:", this::toInt);
        String address = con.askValid("New address:", s -> Validator.text(s, "The address", 0, 200));
        String bank = con.askValid("New bank details:", s -> Validator.text(s, "The bank details", 0, 200));
        String phone = con.askValid("New phone (digits only):", Validator::phone);
        Supplier s = partners.editSupplier(user, id, address, bank, phone);
        con.say("Supplier saved, status " + s.status + ".");
    }

    private void listSuppliers(User user) {
        List<Supplier> list = partners.listSuppliers(user);
        if (list.isEmpty()) {
            con.say("There are no suppliers.");
            return;
        }
        con.say(String.format("%-4s %-26s %-10s %-16s %s", "No.", "Name", "Status", "Phone", "Bank details"));
        for (Supplier s : list) {
            con.say(String.format("%-4d %-26s %-10s %-16s %s", s.id, shorten(s.name, 26), s.status, s.phone, s.bankDetails));
        }
    }

    private void decideSupplier(User user) {
        int id = con.askValid("Supplier number:", this::toInt);
        boolean approve = con.askValid("Type A to approve or R to reject:", s -> {
            String t = s.strip().toUpperCase();
            if (!t.equals("A") && !t.equals("R")) {
                throw new ValidationException("Type A or R.");
            }
            return t.equals("A");
        });
        partners.decide(user, id, approve);
        con.say(approve ? "Supplier approved." : "Supplier rejected.");
    }

    private void addAgent(User user) {
        String name = con.askValid("Agent name:", s -> Validator.text(s, "The agent name", 2, 80));
        String area = con.askValid("Area (optional):", s -> Validator.text(s, "The area", 0, 80));
        String phone = con.askValid("Phone (digits only):", Validator::phone);
        String email = con.askValid("Email:", Validator::email);
        String percentage = con.askValid("Agreed percentage (0 to 100):", s -> {
            Validator.percentage(s);
            return s;
        });
        Agent a = partners.addAgent(user, name, area, phone, email, percentage);
        con.say("Agent saved with number " + a.id + ".");
    }

    private void listAgents(User user) {
        List<Agent> list = partners.listAgents(user);
        if (list.isEmpty()) {
            con.say("There are no agents.");
            return;
        }
        con.say(String.format("%-4s %-26s %-14s %8s %9s %7s", "No.", "Name", "Area", "Percent", "Bookings", "Visits"));
        for (Agent a : list) {
            con.say(String.format("%-4d %-26s %-14s %8s %9d %7d", a.id, shorten(a.name, 26), shorten(a.area, 14), a.percentage, a.bookings, a.visits));
        }
    }

    // ---------- accounting ----------

    private void postEntry(User user) {
        String date = con.askValid("Date (yyyy-mm-dd):", s -> {
            Validator.date(s, clock);
            return s;
        });
        String description = con.askValid("Description:", s -> Validator.text(s, "The description", 1, 200));
        List<AccountingService.LineInput> lines = new ArrayList<>();
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        while (true) {
            String code = con.ask("Account code of line " + (lines.size() + 1) + " (leave empty to finish):").strip();
            if (code.isEmpty()) {
                break;
            }
            try {
                Account account = accounting.account(Validator.accountCode(code));
                if (!account.postable) {
                    throw new ValidationException("That is a group account. Post to one of its accounts.");
                }
                boolean isDebit = con.askValid("Side (D = debit, C = credit):", s -> {
                    String t = s.strip().toUpperCase();
                    if (!t.equals("D") && !t.equals("C")) {
                        throw new ValidationException("Type D or C.");
                    }
                    return t.equals("D");
                });
                String amount = con.askValid("Amount:", s -> validMoney(s, "amount", false));
                lines.add(new AccountingService.LineInput(account.code, isDebit ? amount : "", isDebit ? "" : amount));
                BigDecimal value = new BigDecimal(amount);
                if (isDebit) {
                    debit = debit.add(value);
                } else {
                    credit = credit.add(value);
                }
                con.say("  Debit so far " + debit + ", credit so far " + credit + ".");
            } catch (ValidationException e) {
                con.say("  " + e.getMessage());
            }
        }
        int number = accounting.post(user, date, description, lines);
        con.say("Entry " + number + " was saved.");
    }

    private void addAccount(User user) {
        String code = con.askValid("New account code (digits only):", Validator::accountCode);
        String name = con.askValid("Account name:", s -> Validator.text(s, "The account name", 2, 80));
        String parent = con.ask("Parent group code (leave empty for a top-level account):");
        boolean postable = con.askValid("Can entries be posted to it? (Y or N):", s -> {
            String t = s.strip().toUpperCase();
            if (!t.equals("Y") && !t.equals("N")) {
                throw new ValidationException("Type Y or N.");
            }
            return t.equals("Y");
        });
        accounting.addAccount(user, code, name, parent, postable);
        con.say("Account saved.");
    }

    private void trialBalance(User user) {
        String from = con.ask("From date (yyyy-mm-dd, leave empty for no limit):");
        String to = con.ask("To date (yyyy-mm-dd, leave empty for no limit):");
        AccountingService.TrialBalance tb = accounting.trialBalance(user, from, to);
        con.say(String.format("%-34s %16s %16s", "Account", "Debit", "Credit"));
        for (AccountTree.Row row : tb.rows()) {
            String label = "  ".repeat(row.level()) + row.node().account.code + " " + row.node().account.name;
            con.say(String.format("%-34s %16s %16s", shorten(label, 34), row.node().debit, row.node().credit));
        }
        con.say(String.format("%-34s %16s %16s", "Total", tb.totalDebit(), tb.totalCredit()));
        con.say(tb.balanced() ? "The books balance." : "WARNING: the books do NOT balance.");
    }

    private void ledger(User user) {
        String code = con.askValid("Account code:", Validator::accountCode);
        String from = con.ask("From date (yyyy-mm-dd, leave empty for no limit):");
        String to = con.ask("To date (yyyy-mm-dd, leave empty for no limit):");
        AccountingService.Ledger l = accounting.ledger(user, code, from, to);
        con.say("Ledger of " + l.code() + " " + l.name() + ". Opening balance " + l.opening() + ".");
        for (AccountingService.LedgerRow r : l.rows()) {
            con.say(String.format("%-5d %-10s %-28s %12s %12s %12s", r.entryNumber(), r.date(), shorten(r.description(), 28), r.debit(), r.credit(), r.balance()));
        }
        con.say("Closing balance " + l.closing() + " (debit minus credit).");
    }

    // ---------- users, log, password ----------

    private void createUser(User admin) {
        String username = con.askValid("Username:", Validator::username);
        String name = con.askValid("Full name:", Validator::personName);
        Role[] roles = Role.values();
        for (int i = 0; i < roles.length; i++) {
            con.say("  " + (i + 1) + ") " + roles[i].label());
        }
        Role role = con.askValid("Role number:", s -> {
            int n = toInt(s);
            if (n < 1 || n > roles.length) {
                throw new ValidationException("Choose a number from the list.");
            }
            return roles[n - 1];
        });
        String temporary = con.askPasswordValid("Temporary password (the user must change it at the first sign-in):", p -> {
            Validator.password(p, username);
            return p;
        });
        users.create(admin, username, name, role, temporary);
        con.say("User " + username + " was created.");
    }

    private void manageUser(User admin) {
        for (User u : users.list(admin)) {
            con.say("  " + u.username + "  " + u.role.label() + (u.active ? "" : "  (disabled)"));
        }
        String username = con.ask("Username:");
        String what = con.askValid("Type D to disable, E to enable, R to change the role:", s -> {
            String t = s.strip().toUpperCase();
            if (!t.equals("D") && !t.equals("E") && !t.equals("R")) {
                throw new ValidationException("Type D, E or R.");
            }
            return t;
        });
        if (what.equals("R")) {
            Role[] roles = Role.values();
            for (int i = 0; i < roles.length; i++) {
                con.say("  " + (i + 1) + ") " + roles[i].label());
            }
            Role role = con.askValid("New role number:", s -> {
                int n = toInt(s);
                if (n < 1 || n > roles.length) {
                    throw new ValidationException("Choose a number from the list.");
                }
                return roles[n - 1];
            });
            users.setRole(admin, username, role);
        } else {
            users.setActive(admin, username, what.equals("E"));
        }
        con.say("Done.");
    }

    private void viewLog(User user) {
        ctx.need(user, Permission.VIEW_LOG);
        for (LogEntry e : ctx.recentLog(40)) {
            con.say(TIME.format(Instant.ofEpochMilli(e.time())) + "  " + e.user() + "  " + e.action() + "  " + e.detail());
        }
    }

    private void changePassword(User user) {
        String current = con.askPassword("Current password:");
        String next = con.askPasswordValid("New password (12 or more characters, with a letter and a digit):", p -> {
            Validator.password(p, user.username);
            return p;
        });
        String again = con.askPassword("Repeat the new password:");
        if (!next.equals(again)) {
            throw new ValidationException("The two passwords are different.");
        }
        auth.changePassword(user, current, next);
        con.say("Password changed.");
    }

    // ---------- small helpers ----------

    private int toInt(String s) {
        try {
            return Integer.parseInt(s.strip());
        } catch (NumberFormatException e) {
            throw new ValidationException("Type a whole number.");
        }
    }

    private int toOptionalInt(String s) {
        return s.isBlank() ? 0 : toInt(s);
    }

    /** Checks an amount (throws ValidationException if wrong) and returns the text as typed, trimmed. */
    private static String validMoney(String raw, String what, boolean zeroAllowed) {
        Validator.money(raw, what, zeroAllowed);
        return raw.strip();
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String s, String what) {
        try {
            return Enum.valueOf(type, s.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Type " + what + ".");
        }
    }

    private static String joinNames(Set<? extends Enum<?>> values) {
        List<String> names = new ArrayList<>();
        for (Enum<?> v : values) {
            names.add(v.name());
        }
        return String.join(", ", names);
    }

    private static String money(BigDecimal v) {
        return v == null ? "-" : v.toPlainString();
    }

    private static String shorten(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
