package trivnix;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The books: the chart of accounts, journal entries, the trial balance and the ledger. All money is BigDecimal (exact). */
public final class AccountingService {
    /** One line as typed: a code and the text of the debit and credit boxes (exactly one should be filled). */
    public record LineInput(String code, String debit, String credit) {
    }

    public record TrialBalance(List<AccountTree.Row> rows, BigDecimal totalDebit, BigDecimal totalCredit, boolean balanced, int depth) {
    }

    public record LedgerRow(int entryNumber, LocalDate date, String description, BigDecimal debit, BigDecimal credit, BigDecimal balance) {
    }

    public record Ledger(String code, String name, BigDecimal opening, List<LedgerRow> rows, BigDecimal closing) {
    }

    private final Context ctx;

    public AccountingService(Context ctx) {
        this.ctx = ctx;
    }

    public Account addAccount(User user, String code, String name, String parentCode, boolean postable) {
        ctx.need(user, Permission.MANAGE_ACCOUNTS);
        String c = Validator.accountCode(code);
        for (Account a : ctx.db.accounts) {
            if (a.code.equals(c)) {
                throw new ValidationException("An account with that code already exists.");
            }
        }
        String n = Validator.text(name, "The account name", 2, 80);
        String parent = parentCode == null ? "" : parentCode.strip();
        if (!parent.isEmpty()) {
            Account p = account(Validator.accountCode(parent));
            if (p.postable) {
                throw new ValidationException("The parent must be a group account.");
            }
        }
        Account a = new Account(c, n, parent, postable);
        ctx.db.accounts.add(a);
        ctx.record(user.username, "ACCOUNT_ADDED", c + " " + n);
        ctx.db.save();
        return a;
    }

    /** Saves a journal entry only if every check passes and total debit equals total credit exactly. Returns its number. */
    public int post(User user, String dateText, String description, List<LineInput> inputs) {
        ctx.need(user, Permission.POST_ENTRY);
        LocalDate date = Validator.date(dateText, ctx.clock);
        String text = Validator.text(description, "The description", 1, 200);
        if (inputs == null || inputs.size() < 2) {
            throw new ValidationException("An entry needs at least 2 lines.");
        }
        List<JournalEntry.Line> lines = new ArrayList<>();
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;
        for (LineInput in : inputs) {
            Account account = account(Validator.accountCode(in.code()));
            if (!account.postable) {
                throw new ValidationException("Account " + account.code + " is a group account. Post to one of its accounts.");
            }
            boolean hasDebit = in.debit() != null && !in.debit().isBlank();
            boolean hasCredit = in.credit() != null && !in.credit().isBlank();
            if (hasDebit && hasCredit) {
                throw new ValidationException("A line has either a debit or a credit, not both.");
            }
            if (!hasDebit && !hasCredit) {
                throw new ValidationException("Every line needs an amount.");
            }
            if (hasDebit) {
                BigDecimal d = Validator.money(in.debit(), "debit amount", false);
                lines.add(new JournalEntry.Line(account.code, d, BigDecimal.ZERO.setScale(2)));
                totalDebit = totalDebit.add(d);
            } else {
                BigDecimal c = Validator.money(in.credit(), "credit amount", false);
                lines.add(new JournalEntry.Line(account.code, BigDecimal.ZERO.setScale(2), c));
                totalCredit = totalCredit.add(c);
            }
        }
        if (totalDebit.compareTo(totalCredit) != 0) {      // exact: even a difference of 0.01 is refused
            throw new ValidationException("The entry does not balance: debit " + totalDebit + ", credit " + totalCredit + ".");
        }
        int number = ctx.db.entries.isEmpty() ? 1 : ctx.db.entries.get(ctx.db.entries.size() - 1).number + 1;
        ctx.db.entries.add(new JournalEntry(number, date, text, user.username, lines));
        ctx.record(user.username, "ENTRY_POSTED", "#" + number + " " + totalDebit);
        ctx.db.save();
        return number;
    }

    /** Every account with its totals; each parent shows the sum of its children. from and to are optional (empty = no limit). */
    public TrialBalance trialBalance(User user, String fromText, String toText) {
        ctx.need(user, Permission.VIEW_REPORTS);
        LocalDate from = optionalDate(fromText);
        LocalDate to = optionalDate(toText);
        checkRange(from, to);
        Map<String, BigDecimal[]> own = new HashMap<>();
        for (JournalEntry e : ctx.db.entries) {
            if ((from != null && e.date.isBefore(from)) || (to != null && e.date.isAfter(to))) {
                continue;
            }
            for (JournalEntry.Line l : e.lines) {
                BigDecimal[] t = own.computeIfAbsent(l.accountCode(), k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
                t[0] = t[0].add(l.debit());
                t[1] = t[1].add(l.credit());
            }
        }
        AccountTree tree = new AccountTree(ctx.db.accounts);
        tree.load(own);
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        for (AccountTree.Node root : tree.roots()) {
            debit = debit.add(root.debit);
            credit = credit.add(root.credit);
        }
        return new TrialBalance(tree.flatten(), debit, credit, debit.compareTo(credit) == 0, tree.depth());
    }

    /** The movements of one account (and of the accounts below it) with a running balance (debit minus credit). */
    public Ledger ledger(User user, String code, String fromText, String toText) {
        ctx.need(user, Permission.VIEW_REPORTS);
        Account account = account(Validator.accountCode(code));
        LocalDate from = optionalDate(fromText);
        LocalDate to = optionalDate(toText);
        checkRange(from, to);
        AccountTree tree = new AccountTree(ctx.db.accounts);
        List<String> codes = AccountTree.codesUnder(tree.find(account.code));
        BigDecimal opening = BigDecimal.ZERO;
        BigDecimal running;
        List<LedgerRow> rows = new ArrayList<>();
        for (JournalEntry e : ctx.db.entries) {
            BigDecimal debit = BigDecimal.ZERO;
            BigDecimal credit = BigDecimal.ZERO;
            for (JournalEntry.Line l : e.lines) {
                if (codes.contains(l.accountCode())) {
                    debit = debit.add(l.debit());
                    credit = credit.add(l.credit());
                }
            }
            if (debit.signum() == 0 && credit.signum() == 0) {
                continue;
            }
            if (from != null && e.date.isBefore(from)) {
                opening = opening.add(debit).subtract(credit);       // earlier movements become the opening balance
            } else if (to == null || !e.date.isAfter(to)) {
                rows.add(new LedgerRow(e.number, e.date, e.description, debit, credit, BigDecimal.ZERO));
            }
        }
        running = opening;
        List<LedgerRow> withBalance = new ArrayList<>();
        for (LedgerRow r : rows) {
            running = running.add(r.debit()).subtract(r.credit());
            withBalance.add(new LedgerRow(r.entryNumber(), r.date(), r.description(), r.debit(), r.credit(), running));
        }
        return new Ledger(account.code, account.name, opening, withBalance, running);
    }

    public Account account(String code) {
        for (Account a : ctx.db.accounts) {
            if (a.code.equals(code)) {
                return a;
            }
        }
        throw new ValidationException("There is no account with that code.");
    }

    public List<Account> accounts() {
        return new ArrayList<>(ctx.db.accounts);
    }

    private LocalDate optionalDate(String text) {
        return text == null || text.isBlank() ? null : Validator.date(text, ctx.clock);
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ValidationException("The first date must not be after the second date.");
        }
    }
}
