package trivnix;

import static trivnix.TestKit.denied;
import static trivnix.TestKit.eq;
import static trivnix.TestKit.ok;
import static trivnix.TestKit.refused;

import java.time.Duration;
import java.time.Instant;

/** VCH-01..21 (vouchers), SUP-01..07 (suppliers) and AGT-01..06 (agents). */
final class BusinessTests {
    private BusinessTests() {
    }

    private static Voucher make(Env e, User by, Voucher.Type type, Voucher.Direction dir) {
        return e.vouchers.create(by, e.request(type, dir, "Guest Ahmed", "100", "50"));
    }

    private static String tryClient(Env e, User by, String client) {
        return refused(() -> e.vouchers.create(by, e.request(Voucher.Type.HOTEL, Voucher.Direction.IN, client, "100", "50")));
    }

    private static String tryPrice(Env e, User by, String price, String cost) {
        return refused(() -> e.vouchers.create(by, e.request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", price, cost)));
    }

    static void register(TestKit k) {
        vouchers(k);
        suppliers(k);
        agents(k);
    }

    private static void vouchers(TestKit k) {
        k.t("VCH-01", "H-0001, H-0002, S-0001, V-0001", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            String a = make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.IN).number;
            String b = make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.IN).number;
            String c = make(e, ops, Voucher.Type.SERVICE, Voucher.Direction.IN).number;
            String d = make(e, ops, Voucher.Type.VIP, Voucher.Direction.IN).number;
            eq(a + "," + b + "," + c + "," + d, "H-0001,H-0002,S-0001,V-0001", "numbers");
            return a + ", " + b + ", " + c + ", " + d;
        });
        k.t("VCH-02", "tIN-26/11/00001, tOUT-26/11/00001, tIN-26/11/00002", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            String a = make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.IN).fileNumber;
            String b = make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.OUT).fileNumber;
            String c = make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.IN).fileNumber;
            eq(a + "," + b + "," + c, "tIN-26/11/00001,tOUT-26/11/00001,tIN-26/11/00002", "file numbers");
            return a + ", " + b + ", " + c;
        });
        k.t("VCH-03", "November ends at 00002, December starts at 00001", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.IN);
            String nov = make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.IN).fileNumber;
            e.clock.set(Instant.parse("2026-12-05T10:00:00Z"));
            String dec = make(e, ops, Voucher.Type.HOTEL, Voucher.Direction.IN).fileNumber;
            eq(nov, "tIN-26/11/00002", "november");
            eq(dec, "tIN-26/12/00001", "december");
            return "November: " + nov + "; December: " + dec;
        });
        k.t("VCH-04", "Refused", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.OPS), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            User ops = e.user(Role.OPS);
            return refused(() -> e.vouchers.create(ops, new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN,
                    "Guest Ahmed", 0, 1, "USD", "100", "50", "")));
        });
        k.t("VCH-05", "Saved", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.FINANCE), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            Voucher v = e.vouchers.create(e.user(Role.OPS), new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN,
                    "Guest Ahmed", 0, 1, "USD", "100", "50", ""));
            return "Saved " + v.number + " with supplier 1";
        });
        k.t("VCH-06", "Refused: more than zero", () -> {
            Env e = new Env();
            String m = tryPrice(e, e.user(Role.OPS), "0", "50");
            eq(m, "The selling price must be more than zero.", "message");
            return m;
        });
        k.t("VCH-07", "Refused", () -> {
            Env e = new Env();
            return tryPrice(e, e.user(Role.OPS), "-5", "50");
        });
        k.t("VCH-08", "Refused", () -> {
            Env e = new Env();
            return tryPrice(e, e.user(Role.OPS), "100", "-1");
        });
        k.t("VCH-09", "All three refused", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            tryPrice(e, ops, "10.123", "50");
            tryPrice(e, ops, "1,5", "50");
            tryPrice(e, ops, "-5", "50");
            eq(e.db.vouchers.size(), 0, "saved vouchers");
            return "10.123, 1,5 and -5 refused; vouchers saved: 0";
        });
        k.t("VCH-10", "999999999.99 accepted; 1000000000 refused", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            e.vouchers.create(ops, e.request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", "999999999.99", "0"));
            String m = tryPrice(e, ops, "1000000000", "0");
            return "999999999.99 accepted; 1000000000 refused: " + m;
        });
        k.t("VCH-11", "Refused with the list of currencies", () -> {
            Env e = new Env();
            String m = refused(() -> e.vouchers.create(e.user(Role.OPS), new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN,
                    "Guest Ahmed", 0, 0, "XYZ", "100", "50", "")));
            ok(m.contains("USD"), "message did not list currencies");
            return m;
        });
        k.t("VCH-12", "1 refused, 80 accepted, 81 refused", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            tryClient(e, ops, "A");
            e.vouchers.create(ops, e.request(Voucher.Type.HOTEL, Voucher.Direction.IN, "a".repeat(80), "100", "50"));
            tryClient(e, ops, "a".repeat(81));
            return "1 character refused; 80 accepted; 81 refused";
        });
        k.t("VCH-13", "Refused with a plain message", () -> {
            Env e = new Env();
            return tryClient(e, e.user(Role.OPS), "Guest\tAhmed");
        });
        k.t("VCH-14", "300 accepted, 301 refused", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            e.vouchers.create(ops, new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", 0, 0, "USD", "100", "50", "n".repeat(300)));
            String m = refused(() -> e.vouchers.create(ops, new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", 0, 0, "USD", "100", "50", "n".repeat(301))));
            return "300 accepted; 301 refused: " + m;
        });
        k.t("VCH-15", "Both refused", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            String a = refused(() -> e.vouchers.create(ops, new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", 99, 0, "USD", "100", "50", "")));
            String s = refused(() -> e.vouchers.create(ops, new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", 0, 99, "USD", "100", "50", "")));
            return a + " / " + s;
        });
        k.t("VCH-16", "Bookings go from 0 to 1", () -> {
            Env e = new Env();
            e.partners.addAgent(e.user(Role.SALES), "Nile Star Travel", "Cairo", "0227000001", "info@nilestar.example", "7.5");
            eq(e.db.agents.get(0).bookings, 0, "before");
            e.vouchers.create(e.user(Role.OPS), new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", 1, 0, "USD", "100", "50", ""));
            eq(e.db.agents.get(0).bookings, 1, "after");
            return "Bookings: 0 before, 1 after";
        });
        k.t("VCH-17", "Refused: needs a price first", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            e.vouchers.create(ops, e.request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", null, null));
            String m = refused(() -> e.vouchers.approve(e.user(Role.HEAD_OPS), "H-0001"));
            eq(e.db.vouchers.get(0).status, Voucher.Status.DRAFT, "status");
            return m;
        });
        k.t("VCH-18", "Status goes SUBMITTED, then APPROVED", () -> {
            Env e = new Env();
            e.vouchers.create(e.user(Role.TRAFFIC_STAFF), e.request(Voucher.Type.SERVICE, Voucher.Direction.IN, "Guest Ahmed", null, null));
            eq(e.db.vouchers.get(0).status, Voucher.Status.SUBMITTED, "after traffic");
            e.vouchers.setPrices(e.user(Role.OPS), "S-0001", "250", "180");
            denied(() -> e.vouchers.approve(e.user(Role.OPS), "S-0001"));     // operations cannot approve
            eq(e.db.vouchers.get(0).status, Voucher.Status.SUBMITTED, "status after a denied approval");
            Voucher seenByTraffic = e.vouchers.list(e.user(Role.TRAFFIC_STAFF)).get(0);
            ok(seenByTraffic.price == null && seenByTraffic.cost == null, "the traffic user who made it can see the price operations added");
            e.vouchers.approve(e.user(Role.HEAD_OPS), "S-0001");
            eq(e.db.vouchers.get(0).status, Voucher.Status.APPROVED, "after approval");
            return "Traffic made it (SUBMITTED), operations priced it, the head approved it (APPROVED)";
        });
        k.t("VCH-19", "Both refused; price unchanged", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            e.hotel(ops, "Guest Ahmed", "100", "50");
            e.vouchers.approve(e.user(Role.HEAD_OPS), "H-0001");
            denied(() -> e.vouchers.approve(ops, "H-0001"));
            String again = refused(() -> e.vouchers.approve(e.user(Role.HEAD_OPS), "H-0001"));
            String change = refused(() -> e.vouchers.setPrices(ops, "H-0001", "999", "1"));
            eq(e.db.vouchers.get(0).price.toPlainString(), "100.00", "price");
            return again + " / " + change;
        });
        k.t("VCH-20", "Hidden, then visible again", () -> {
            Env e = new Env();
            e.hotel(e.user(Role.OPS), "Guest Ahmed", "100", "50");
            e.vouchers.delete(e.user(Role.HEAD_OPS), "H-0001");
            eq(e.vouchers.list(e.user(Role.OPS)).size(), 0, "after delete");
            e.vouchers.restore(e.user(Role.ADMIN), "H-0001");
            eq(e.vouchers.list(e.user(Role.OPS)).size(), 1, "after restore");
            return "Listed: 1, after delete: 0, after restore: 1";
        });
        k.t("VCH-21", "Own draft accepted; another person's draft denied", () -> {
            Env e = new Env();
            User one = e.user("ops.one", Role.OPS);
            User two = e.user("ops.two", Role.OPS);
            e.hotel(one, "Guest Ahmed", "100", "50");
            denied(() -> e.vouchers.submit(two, "H-0001"));
            e.vouchers.submit(one, "H-0001");
            eq(e.db.vouchers.get(0).status, Voucher.Status.SUBMITTED, "status");
            return "ops.two denied; ops.one submitted it (SUBMITTED)";
        });
    }

    private static void suppliers(TestKit k) {
        k.t("SUP-01", "Status PENDING", () -> {
            Env e = new Env();
            Supplier s = e.partners.addSupplier(e.user(Role.OPS), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            eq(s.status, Supplier.Status.PENDING, "status");
            return "Status " + s.status;
        });
        k.t("SUP-02", "Status APPROVED", () -> {
            Env e = new Env();
            Supplier s = e.partners.addSupplier(e.user(Role.FINANCE), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            eq(s.status, Supplier.Status.APPROVED, "status");
            return "Status " + s.status;
        });
        k.t("SUP-03", "Status goes APPROVED to PENDING", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.FINANCE), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            e.partners.editSupplier(e.user(Role.OPS), 1, "Cairo", "new bank", "0233000009");
            eq(e.db.suppliers.get(0).status, Supplier.Status.PENDING, "status");
            return "APPROVED -> " + e.db.suppliers.get(0).status;
        });
        k.t("SUP-04", "Status stays APPROVED", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.FINANCE), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            e.partners.editSupplier(e.user(Role.HEAD_FINANCE), 1, "Cairo", "new bank", "0233000009");
            eq(e.db.suppliers.get(0).status, Supplier.Status.APPROVED, "status");
            return "Status stays " + e.db.suppliers.get(0).status;
        });
        k.t("SUP-05", "Refused", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.FINANCE), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            return refused(() -> e.partners.addSupplier(e.user(Role.FINANCE), "PYRAMIDS view HOTEL", "Giza", "bank", "0233000004"));
        });
        k.t("SUP-06", "Refused", () -> {
            Env e = new Env();
            return refused(() -> e.partners.addSupplier(e.user(Role.FINANCE), "Delta Transfers", "Cairo", "bank", "call-me-now"));
        });
        k.t("SUP-07", "Refused", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.OPS), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            e.partners.decide(e.user(Role.FINANCE), 1, false);
            return refused(() -> e.vouchers.create(e.user(Role.OPS), new VoucherService.Request(Voucher.Type.HOTEL, Voucher.Direction.IN,
                    "Guest Ahmed", 0, 1, "USD", "100", "50", "")));
        });
    }

    private static void agents(TestKit k) {
        k.t("AGT-01", "Agent saved with number 1", () -> {
            Env e = new Env();
            Agent a = e.partners.addAgent(e.user(Role.SALES), "Nile Star Travel", "Cairo", "0227000001", "info@nilestar.example", "7.5");
            eq(a.id, 1, "number");
            return "Saved agent " + a.id + ": " + a.name;
        });
        k.t("AGT-02", "100 accepted; 100.01 and -1 refused", () -> {
            Env e = new Env();
            User sales = e.user(Role.SALES);
            e.partners.addAgent(sales, "Agent One", "Cairo", "0227000001", "one@example.com", "100");
            refused(() -> e.partners.addAgent(sales, "Agent Two", "Cairo", "0227000002", "two@example.com", "100.01"));
            refused(() -> e.partners.addAgent(sales, "Agent Three", "Cairo", "0227000003", "three@example.com", "-1"));
            eq(e.db.agents.size(), 1, "agents");
            return "100 accepted; 100.01 refused; -1 refused";
        });
        k.t("AGT-03", "All refused", () -> {
            Env e = new Env();
            User sales = e.user(Role.SALES);
            for (String bad : new String[] {"not-an-email", "a@b", "@example.com", "a b@example.com"}) {
                refused(() -> e.partners.addAgent(sales, "Agent One", "Cairo", "0227000001", bad, "5"));
            }
            return "4 bad addresses refused";
        });
        k.t("AGT-04", "Refused", () -> {
            Env e = new Env();
            User sales = e.user(Role.SALES);
            e.partners.addAgent(sales, "Nile Star Travel", "Cairo", "0227000001", "one@example.com", "5");
            return refused(() -> e.partners.addAgent(sales, "nile STAR travel", "Giza", "0227000002", "two@example.com", "5"));
        });
        k.t("AGT-05", "Visits go from 0 to 1", () -> {
            Env e = new Env();
            e.partners.addAgent(e.user(Role.SALES), "Nile Star Travel", "Cairo", "0227000001", "one@example.com", "5");
            e.partners.logVisit(e.user(Role.SALES), 1);
            eq(e.db.agents.get(0).visits, 1, "visits");
            return "Visits: 1";
        });
        k.t("AGT-06", "Refused with a plain message", () -> {
            Env e = new Env();
            return refused(() -> e.partners.logVisit(e.user(Role.SALES), 42));
        });
    }
}
