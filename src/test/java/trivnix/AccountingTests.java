package trivnix;

import static trivnix.TestKit.eq;
import static trivnix.TestKit.ok;
import static trivnix.TestKit.refused;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** ACC-01..26: journal entries, the chart of accounts, the trial balance, recursion, and the ledger. */
final class AccountingTests {
    private AccountingTests() {
    }

    private static AccountingService.LineInput dr(String code, String amount) {
        return new AccountingService.LineInput(code, amount, "");
    }

    private static AccountingService.LineInput cr(String code, String amount) {
        return new AccountingService.LineInput(code, "", amount);
    }

    private static int post(Env e, String date, String description, AccountingService.LineInput... lines) {
        return e.acct.post(e.user(Role.FINANCE), date, description, List.of(lines));
    }

    private static String bad(Env e, String date, String description, AccountingService.LineInput... lines) {
        return refused(() -> e.acct.post(e.user(Role.FINANCE), date, description, List.of(lines)));
    }

    /** Four entries over 3 months: capital, a sale, a cost, and a payment. */
    private static void sampleBooks(Env e) {
        post(e, "2026-09-10", "Owner capital paid in", dr("1102", "50000"), cr("3101", "50000"));
        post(e, "2026-10-05", "Hotel sale to an agent", dr("1201", "1500.50"), cr("4101", "1500.50"));
        post(e, "2026-10-20", "Hotel cost paid", dr("5101", "900"), cr("1101", "900.00"));
        post(e, "2026-11-02", "Agent paid", dr("1101", "1000"), cr("1201", "1000"));
    }

    static void register(TestKit k) {
        k.t("ACC-01", "Saved as entry number 1", () -> {
            Env e = new Env();
            int n = post(e, "2026-11-20", "Capital", dr("1101", "100"), cr("3101", "100"));
            eq(n, 1, "number");
            return "Entry " + n + " saved";
        });
        k.t("ACC-02", "Saved as entry number 2", () -> {
            Env e = new Env();
            post(e, "2026-11-20", "Capital", dr("1101", "100"), cr("3101", "100"));
            int n = post(e, "2026-11-21", "More capital", dr("1101", "50"), cr("3101", "50"));
            eq(n, 2, "number");
            return "Entry " + n + " saved";
        });
        k.t("ACC-03", "Refused: at least 2 lines", () -> {
            Env e = new Env();
            String m = bad(e, "2026-11-20", "One line", dr("1101", "100"));
            eq(e.db.entries.size(), 0, "entries");
            return m;
        });
        k.t("ACC-04", "Refused, nothing saved", () -> {
            Env e = new Env();
            String m = bad(e, "2026-11-20", "Unbalanced", dr("1101", "100"), cr("3101", "90"));
            eq(e.db.entries.size(), 0, "entries");
            return m;
        });
        k.t("ACC-05", "Refused", () -> {
            Env e = new Env();
            return bad(e, "2026-11-20", "Off by a cent", dr("1101", "100.01"), cr("3101", "100.00"));
        });
        k.t("ACC-06", "Accepted: 0.30 against 0.30", () -> {
            Env e = new Env();
            post(e, "2026-11-20", "Pennies", dr("1101", "0.10"), dr("1101", "0.20"), cr("3101", "0.30"));
            String m = bad(e, "2026-11-20", "Pennies, one cent off", dr("1101", "0.10"), dr("1101", "0.20"), cr("3101", "0.31"));
            eq(e.db.entries.size(), 1, "entries");
            return "Entry saved; debit 0.10 + 0.20 = credit 0.30. With 0.31 it is refused: " + m;
        });
        k.t("ACC-07", "Refused", () -> {
            Env e = new Env();
            return bad(e, "2026-11-20", "No such account", dr("9999", "10"), cr("3101", "10"));
        });
        k.t("ACC-08", "Refused", () -> {
            Env e = new Env();
            return bad(e, "2026-11-20", "Group account", dr("11", "10"), cr("3101", "10"));
        });
        k.t("ACC-09", "Refused", () -> {
            Env e = new Env();
            return bad(e, "2026-11-20", "Both sides", new AccountingService.LineInput("1101", "10", "10"), cr("3101", "10"));
        });
        k.t("ACC-10", "Refused", () -> {
            Env e = new Env();
            return bad(e, "2026-11-20", "No amount", new AccountingService.LineInput("1101", "", ""), cr("3101", "10"));
        });
        k.t("ACC-11", "Refused", () -> {
            Env e = new Env();
            return bad(e, "2026-11-20", "Negative", dr("1101", "-10"), cr("3101", "-10"));
        });
        k.t("ACC-12", "Refused", () -> {
            Env e = new Env();
            return bad(e, "2026-02-30", "No such day", dr("1101", "10"), cr("3101", "10"));
        });
        k.t("ACC-13", "Refused", () -> {
            Env e = new Env();
            return bad(e, "tomorrow", "Text date", dr("1101", "10"), cr("3101", "10"));
        });
        k.t("ACC-14", "Refused", () -> {
            Env e = new Env();
            return bad(e, "20-11-2026", "Wrong way round", dr("1101", "10"), cr("3101", "10"));
        });
        k.t("ACC-15", "2028-01-01 and 1999-12-31 refused; the limits themselves accepted", () -> {
            Env e = new Env();
            bad(e, "2028-01-01", "Too far ahead", dr("1101", "10"), cr("3101", "10"));
            bad(e, "1999-12-31", "Too old", dr("1101", "10"), cr("3101", "10"));
            post(e, "2000-01-01", "Oldest", dr("1101", "10"), cr("3101", "10"));
            post(e, "2027-11-20", "One year ahead", dr("1101", "10"), cr("3101", "10"));
            return "Too far ahead and too old refused; 2000-01-01 and 2027-11-20 accepted";
        });
        k.t("ACC-16", "Empty refused, 200 accepted, 201 refused", () -> {
            Env e = new Env();
            bad(e, "2026-11-20", "", dr("1101", "10"), cr("3101", "10"));
            post(e, "2026-11-20", "d".repeat(200), dr("1101", "10"), cr("3101", "10"));
            bad(e, "2026-11-20", "d".repeat(201), dr("1101", "10"), cr("3101", "10"));
            return "Empty refused; 200 characters accepted; 201 refused";
        });
        k.t("ACC-17", "Refused", () -> {
            Env e = new Env();
            return refused(() -> e.acct.addAccount(e.user(Role.FINANCE), "1101", "Another cash box", "11", true));
        });
        k.t("ACC-18", "Refused", () -> {
            Env e = new Env();
            return refused(() -> e.acct.addAccount(e.user(Role.FINANCE), "12A4", "Bad code", "11", true));
        });
        k.t("ACC-19", "Both totals are equal", () -> {
            Env e = new Env();
            sampleBooks(e);
            AccountingService.TrialBalance tb = e.acct.trialBalance(e.user(Role.FINANCE), "", "");
            eq(tb.totalDebit().compareTo(tb.totalCredit()), 0, "totals");
            ok(tb.balanced(), "balanced flag");
            return "Total debit " + tb.totalDebit() + " = total credit " + tb.totalCredit();
        });
        k.t("ACC-20", "Every parent equals the sum of its children", () -> {
            Env e = new Env();
            sampleBooks(e);
            AccountingService.TrialBalance tb = e.acct.trialBalance(e.user(Role.FINANCE), "", "");
            int parents = 0;
            for (AccountTree.Row row : tb.rows()) {
                if (row.node().children.isEmpty()) {
                    continue;
                }
                BigDecimal d = BigDecimal.ZERO;
                BigDecimal c = BigDecimal.ZERO;
                for (AccountTree.Node child : row.node().children) {
                    d = d.add(child.debit);
                    c = c.add(child.credit);
                }
                eq(row.node().debit.compareTo(d), 0, "debit of " + row.node().account.code);
                eq(row.node().credit.compareTo(c), 0, "credit of " + row.node().account.code);
                parents++;
            }
            ok(parents >= 6, "too few parents checked");
            return parents + " parent accounts checked; e.g. 'Cash and bank' = cash box + bank";
        });
        k.t("ACC-21", "Depth 3; a lone account is 1", () -> {
            Env e = new Env();
            eq(new AccountTree(e.db.accounts).depth(), 3, "depth");
            eq(new AccountTree(List.of(new Account("7", "Alone", "", true))).depth(), 1, "lone account");
            eq(new AccountTree(List.of()).depth(), 0, "empty tree");
            return "Chart depth 3; one account 1; no accounts 0";
        });
        k.t("ACC-22", "'1', '11', '1101'... with levels 0, 1, 2", () -> {
            Env e = new Env();
            List<AccountTree.Row> rows = new AccountTree(e.db.accounts).flatten();
            List<String> first = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                first.add(rows.get(i).node().account.code + ":" + rows.get(i).level());
            }
            eq(String.join(",", first), "1:0,11:1,1101:2,1102:2", "first rows");
            for (AccountTree.Row row : rows) {
                String parent = row.node().account.parentCode;
                if (!parent.isEmpty()) {
                    int parentAt = -1;
                    int childAt = -1;
                    for (int i = 0; i < rows.size(); i++) {
                        if (rows.get(i).node().account.code.equals(parent)) {
                            parentAt = i;
                        }
                        if (rows.get(i) == row) {
                            childAt = i;
                        }
                    }
                    ok(parentAt < childAt, row.node().account.code + " came before its parent");
                }
            }
            return String.join(", ", first) + " ... (" + rows.size() + " accounts, every parent before its children)";
        });
        k.t("ACC-23", "Only the November entry remains", () -> {
            Env e = new Env();
            sampleBooks(e);
            AccountingService.TrialBalance tb = e.acct.trialBalance(e.user(Role.FINANCE), "2026-11-01", "2026-11-30");
            eq(tb.totalDebit().toPlainString(), "1000.00", "debit");
            return "November only: total debit " + tb.totalDebit();
        });
        k.t("ACC-24", "Rows with a running balance and a closing balance", () -> {
            Env e = new Env();
            sampleBooks(e);
            AccountingService.Ledger l = e.acct.ledger(e.user(Role.FINANCE), "1101", "", "");
            eq(l.rows().size(), 2, "rows");
            eq(l.rows().get(0).balance().toPlainString(), "-900.00", "after the cost");
            eq(l.closing().toPlainString(), "100.00", "closing");
            return "Cash box: -900.00 after the cost, closing balance " + l.closing();
        });
        k.t("ACC-25", "Opening balance includes the earlier movements", () -> {
            Env e = new Env();
            sampleBooks(e);
            AccountingService.Ledger l = e.acct.ledger(e.user(Role.FINANCE), "1101", "2026-11-01", "");
            eq(l.opening().toPlainString(), "-900.00", "opening");
            eq(l.rows().size(), 1, "rows");
            eq(l.closing().toPlainString(), "100.00", "closing");
            return "Opening " + l.opening() + ", 1 row, closing " + l.closing();
        });
        k.t("ACC-26", "Refused with a plain message", () -> {
            Env e = new Env();
            return refused(() -> e.acct.ledger(e.user(Role.FINANCE), "9999", "", ""));
        });
    }
}
