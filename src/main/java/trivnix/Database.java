package trivnix;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * All the data lives in memory and is saved to plain text files (one per table, one row per line, fields separated by a tab).
 * Files are written to a temporary file first and then renamed, so a crash never leaves half a file, and they are readable
 * by the owner only.
 */
public final class Database {
    private static final boolean POSIX = FileSystems.getDefault().supportedFileAttributeViews().contains("posix");

    public final Path dir;
    public final List<User> users = new ArrayList<>();
    public final List<Lockout> lockouts = new ArrayList<>();
    public final List<Supplier> suppliers = new ArrayList<>();
    public final List<Agent> agents = new ArrayList<>();
    public final List<Voucher> vouchers = new ArrayList<>();
    public final List<Account> accounts = new ArrayList<>();
    public final List<JournalEntry> entries = new ArrayList<>();
    public final List<LogEntry> log = new ArrayList<>();
    public final Map<String, Integer> counters = new TreeMap<>();

    /** Opens the data folder (creating it if needed) and loads every table. */
    public Database(Path dir) {
        this.dir = dir;
        try {
            Files.createDirectories(dir, ownerOnly("rwx------"));
        } catch (IOException e) {
            throw new DataFileException("The data folder cannot be created or opened.", e);
        }
        load();
        if (accounts.isEmpty()) {
            accounts.addAll(defaultChart());
            save();
        }
    }

    /** The chart of accounts a new installation starts with. */
    public static List<Account> defaultChart() {
        return List.of(
                new Account("1", "Assets", "", false),
                new Account("11", "Cash and bank", "1", false),
                new Account("1101", "Cash box", "11", true),
                new Account("1102", "Bank account", "11", true),
                new Account("12", "Receivables", "1", false),
                new Account("1201", "Agents receivable", "12", true),
                new Account("2", "Liabilities", "", false),
                new Account("2101", "Suppliers payable", "2", true),
                new Account("3", "Equity", "", false),
                new Account("3101", "Owner capital", "3", true),
                new Account("4", "Revenue", "", false),
                new Account("4101", "Hotel sales", "4", true),
                new Account("4102", "Service sales", "4", true),
                new Account("5", "Expenses", "", false),
                new Account("5101", "Hotel and service costs", "5", true),
                new Account("5102", "Salaries", "5", true));
    }

    /** Next number of a counter (voucher numbers, file numbers...). Saved with the next save(). */
    public int nextCounter(String key) {
        int next = counters.getOrDefault(key, 0) + 1;
        counters.put(key, next);
        return next;
    }

    // ---------- saving ----------

    public void save() {
        List<String[]> rows = new ArrayList<>();
        for (User u : users) {
            rows.add(u.toRow());
        }
        write("users", rows);
        rows = new ArrayList<>();
        for (Lockout l : lockouts) {
            rows.add(l.toRow());
        }
        write("lockouts", rows);
        rows = new ArrayList<>();
        for (Supplier s : suppliers) {
            rows.add(s.toRow());
        }
        write("suppliers", rows);
        rows = new ArrayList<>();
        for (Agent a : agents) {
            rows.add(a.toRow());
        }
        write("agents", rows);
        rows = new ArrayList<>();
        for (Voucher v : vouchers) {
            rows.add(v.toRow());
        }
        write("vouchers", rows);
        rows = new ArrayList<>();
        for (Account a : accounts) {
            rows.add(a.toRow());
        }
        write("accounts", rows);
        List<String[]> entryRows = new ArrayList<>();
        List<String[]> lineRows = new ArrayList<>();
        for (JournalEntry e : entries) {
            entryRows.add(new String[] {String.valueOf(e.number), e.date.toString(), e.description, e.createdBy});
            for (JournalEntry.Line l : e.lines) {
                lineRows.add(new String[] {String.valueOf(e.number), l.accountCode(), l.debit().toPlainString(), l.credit().toPlainString()});
            }
        }
        write("entries", entryRows);
        write("entry_lines", lineRows);
        rows = new ArrayList<>();
        for (Map.Entry<String, Integer> c : counters.entrySet()) {
            rows.add(new String[] {c.getKey(), String.valueOf(c.getValue())});
        }
        write("counters", rows);
        rows = new ArrayList<>();
        for (LogEntry l : log) {
            rows.add(l.toRow());
        }
        write("log", rows);
    }

    private void write(String table, List<String[]> rows) {
        StringBuilder text = new StringBuilder();
        for (String[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                if (i > 0) {
                    text.append('\t');
                }
                text.append(escape(row[i]));
            }
            text.append('\n');
        }
        Path target = dir.resolve(table + ".tsv");
        Path temp = null;
        try {
            temp = Files.createTempFile(dir, table, ".tmp", ownerOnly("rw-------"));
            Files.writeString(temp, text, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // nothing more can be done
                }
            }
            throw new DataFileException("The data could not be saved. Nothing was changed on disk.", e);
        }
    }

    // ---------- loading ----------

    private void load() {
        try {
            for (String[] r : read("users", 6)) {
                users.add(User.fromRow(r));
            }
            for (String[] r : read("lockouts", 4)) {
                lockouts.add(Lockout.fromRow(r));
            }
            for (String[] r : read("suppliers", 7)) {
                suppliers.add(Supplier.fromRow(r));
            }
            for (String[] r : read("agents", 9)) {
                agents.add(Agent.fromRow(r));
            }
            for (String[] r : read("vouchers", 17)) {
                vouchers.add(Voucher.fromRow(r));
            }
            for (String[] r : read("accounts", 4)) {
                accounts.add(Account.fromRow(r));
            }
            List<String[]> lineRows = read("entry_lines", 4);
            for (String[] r : read("entries", 4)) {
                List<JournalEntry.Line> lines = new ArrayList<>();
                for (String[] l : lineRows) {              // a for loop over the lines of this entry
                    if (l[0].equals(r[0])) {
                        lines.add(new JournalEntry.Line(l[1], new java.math.BigDecimal(l[2]), new java.math.BigDecimal(l[3])));
                    }
                }
                entries.add(new JournalEntry(Integer.parseInt(r[0]), java.time.LocalDate.parse(r[1]), r[2], r[3], lines));
            }
            for (String[] r : read("counters", 2)) {
                counters.put(r[0], Integer.parseInt(r[1]));
            }
            for (String[] r : read("log", 4)) {
                log.add(LogEntry.fromRow(r));
            }
        } catch (DataFileException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DataFileException("A data file is damaged. Restore it from a backup or ask the administrator.", e);
        }
    }

    private List<String[]> read(String table, int columns) {
        Path file = dir.resolve(table + ".tsv");
        List<String[]> rows = new ArrayList<>();
        if (!Files.exists(file)) {
            return rows;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.isEmpty()) {
                    continue;
                }
                String[] parts = line.split("\t", -1);
                if (parts.length != columns) {
                    throw new DataFileException("The data file '" + table + ".tsv' is damaged. Restore it from a backup or ask the administrator.", null);
                }
                for (int i = 0; i < parts.length; i++) {
                    parts[i] = unescape(parts[i]);
                }
                rows.add(parts);
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof DataFileException d) {
                throw d;
            }
            throw new DataFileException("The data file '" + table + ".tsv' is damaged or cannot be read. Restore it from a backup or ask the administrator.", e);
        }
        return rows;
    }

    /** A backslash, tab and line break inside a value are written as \\ \t \n \r so they survive saving and loading. */
    static String escape(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> b.append("\\\\");
                case '\t' -> b.append("\\t");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                default -> b.append(c);
            }
        }
        return b.toString();
    }

    static String unescape(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\') {
                b.append(c);
                continue;
            }
            if (++i >= s.length()) {
                throw new IllegalArgumentException("dangling backslash");
            }
            switch (s.charAt(i)) {
                case '\\' -> b.append('\\');
                case 't' -> b.append('\t');
                case 'n' -> b.append('\n');
                case 'r' -> b.append('\r');
                default -> throw new IllegalArgumentException("bad escape");
            }
        }
        return b.toString();
    }

    /** Writes the technical detail of an unexpected error to errors.log (owner only), under the reference the person is shown. */
    public void logError(String reference, Throwable t) {
        try {
            Path file = dir.resolve("errors.log");
            if (!Files.exists(file)) {
                Files.createFile(file, ownerOnly("rw-------"));
            }
            StringBuilder text = new StringBuilder(Instant.now() + " " + reference + " " + t + "\n");
            for (StackTraceElement el : t.getStackTrace()) {
                text.append("    at ").append(el).append('\n');
            }
            Files.writeString(file, text, StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // the person still gets the reference; there is nothing more to do
        }
    }

    private static FileAttribute<?>[] ownerOnly(String perms) {
        if (!POSIX) {
            return new FileAttribute<?>[0];
        }
        return new FileAttribute<?>[] {PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(perms))};
    }
}
