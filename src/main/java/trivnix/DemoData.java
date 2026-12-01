package trivnix;

import java.io.PrintStream;
import java.time.Clock;
import java.util.List;

/** Made-up demo data (no real people or companies) so the program can be tried at once. Used by --demo and by the tests. */
public final class DemoData {
    public static final String PASSWORD = "Demo-Passw0rd-2026";

    private DemoData() {
    }

    /** Fills an EMPTY data folder: one user per role, two agents, two suppliers, a few vouchers and journal entries. */
    public static void seed(Database db, Clock clock, PrintStream out) {
        if (!db.users.isEmpty()) {
            out.println("The data folder already has users, so no demo data was added.");
            return;
        }
        Context ctx = new Context(db, clock);
        AuthService auth = new AuthService(ctx);
        UserService users = new UserService(ctx);
        PartnerService partners = new PartnerService(ctx);
        VoucherService vouchers = new VoucherService(ctx, partners);
        AccountingService accounting = new AccountingService(ctx);

        User admin = auth.createFirstAdmin("demo.admin", "Demo Admin", PASSWORD);
        String[][] people = {
            {"demo.finance", "Demo Finance", "FINANCE"}, {"demo.financemgr", "Demo Finance Manager", "HEAD_FINANCE"},
            {"demo.headops", "Demo Head Ops", "HEAD_OPS"}, {"demo.headcontracting", "Demo Head Contracting", "HEAD_CONTRACTING"},
            {"demo.ops", "Demo Operations", "OPS"}, {"demo.headtraffic", "Demo Head Traffic", "HEAD_TRAFFIC"},
            {"demo.traffic", "Demo Traffic Staff", "TRAFFIC_STAFF"}, {"demo.sales", "Demo Sales", "SALES"}};
        for (String[] p : people) {
            User u = users.create(admin, p[0], p[1], Role.valueOf(p[2]), PASSWORD);
            u.mustChangePassword = false;   // demo users can sign in at once
        }
        User sales = find(db, "demo.sales");
        User finance = find(db, "demo.finance");
        User ops = find(db, "demo.ops");
        partners.addAgent(sales, "Nile Star Travel", "Cairo", "0227000001", "info@nilestar.example", "7.5");
        partners.addAgent(sales, "Red Sea Holidays", "Hurghada", "0653000002", "hello@redsea.example", "5");
        partners.addSupplier(finance, "Pyramids View Hotel", "Giza", "Demo bank 0001", "0233000003");
        partners.addSupplier(ops, "Delta Transfers", "Cairo", "Demo bank 0002", "0222000004");
        vouchers.create(ops, new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", 1, 1,
                "USD", "1500.50", "900", "Demo voucher"));
        accounting.post(finance, "2026-11-01", "Owner capital paid in", List.of(
                new AccountingService.LineInput("1102", "50000", ""), new AccountingService.LineInput("3101", "", "50000")));
        accounting.post(finance, "2026-11-05", "Hotel sale to an agent", List.of(
                new AccountingService.LineInput("1201", "1500.50", ""), new AccountingService.LineInput("4101", "", "1500.50")));
        out.println("Demo data added. Every demo user has the password " + PASSWORD + ".");
        out.println("Demo users: demo.admin, demo.finance, demo.financemgr, demo.headops, demo.headcontracting, demo.ops, demo.headtraffic, demo.traffic, demo.sales.");
    }

    private static User find(Database db, String username) {
        return db.users.stream().filter(u -> u.username.equals(username)).findFirst().orElseThrow();
    }
}
