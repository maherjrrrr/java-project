package trivnix;

import static trivnix.TestKit.denied;
import static trivnix.TestKit.eq;
import static trivnix.TestKit.ok;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** PRM-01..21: who may do what, and that the rules hold in the services and not only in the menu. */
final class PermissionTests {
    private PermissionTests() {
    }

    /** The table from the design, written out by hand and independent of Role.can. */
    private static Map<Role, Set<Permission>> expected() {
        Map<Role, Set<Permission>> m = new EnumMap<>(Role.class);
        Set<Permission> finance = EnumSet.of(Permission.POST_ENTRY, Permission.VIEW_REPORTS, Permission.MANAGE_ACCOUNTS,
                Permission.APPROVE_SUPPLIER, Permission.ADD_SUPPLIER, Permission.VIEW_SUPPLIERS, Permission.ADD_AGENT,
                Permission.VIEW_AGENTS, Permission.VIEW_VOUCHERS, Permission.SEE_PRICES);
        Set<Permission> head = EnumSet.of(Permission.CREATE_VOUCHER, Permission.VIEW_VOUCHERS, Permission.SEE_PRICES,
                Permission.APPROVE_VOUCHER, Permission.DELETE_VOUCHER, Permission.ADD_SUPPLIER, Permission.VIEW_SUPPLIERS,
                Permission.VIEW_AGENTS);
        Set<Permission> traffic = EnumSet.of(Permission.CREATE_VOUCHER, Permission.VIEW_VOUCHERS);
        m.put(Role.ADMIN, EnumSet.allOf(Permission.class));
        m.put(Role.FINANCE, finance);
        m.put(Role.HEAD_FINANCE, finance);
        m.put(Role.HEAD_OPS, head);
        m.put(Role.HEAD_CONTRACTING, head);
        m.put(Role.OPS, EnumSet.of(Permission.CREATE_VOUCHER, Permission.VIEW_VOUCHERS, Permission.SEE_PRICES,
                Permission.ADD_SUPPLIER, Permission.VIEW_SUPPLIERS, Permission.VIEW_AGENTS));
        m.put(Role.HEAD_TRAFFIC, traffic);
        m.put(Role.TRAFFIC_STAFF, traffic);
        m.put(Role.SALES, EnumSet.of(Permission.ADD_AGENT, Permission.VIEW_AGENTS, Permission.LOG_VISIT));
        return m;
    }

    static void register(TestKit k) {
        k.t("PRM-01", "All 153 answers match the written table", () -> {
            Map<Role, Set<Permission>> table = expected();
            int checked = 0;
            for (Role r : Role.values()) {
                for (Permission p : Permission.values()) {
                    eq(r.can(p), table.get(r).contains(p), r + " / " + p);
                    checked++;
                }
            }
            eq(checked, 153, "cells");
            return Role.values().length + " roles x " + Permission.values().length + " permissions = " + checked + " answers, 0 differ";
        });
        k.t("PRM-02", "Denied", () -> {
            Env e = new Env();
            return denied(() -> e.vouchers.list(e.user(Role.SALES)));
        });
        k.t("PRM-03", "Denied", () -> {
            Env e = new Env();
            return denied(() -> e.hotel(e.user(Role.SALES), "Guest Ahmed", "100", "50"));
        });
        k.t("PRM-04", "Denied", () -> {
            Env e = new Env();
            User staff = e.user(Role.TRAFFIC_STAFF);
            return denied(() -> e.vouchers.create(staff, e.request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", null, null)));
        });
        k.t("PRM-05", "Saved with no prices, status SUBMITTED", () -> {
            Env e = new Env();
            User staff = e.user(Role.TRAFFIC_STAFF);
            Voucher v = e.vouchers.create(staff, e.request(Voucher.Type.SERVICE, Voucher.Direction.IN, "Guest Ahmed", null, null));
            eq(v.status, Voucher.Status.SUBMITTED, "status");
            ok(v.price == null && v.cost == null, "has prices");
            return "Saved " + v.number + ", prices empty, status " + v.status;
        });
        k.t("PRM-06", "Denied", () -> {
            Env e = new Env();
            User staff = e.user(Role.TRAFFIC_STAFF);
            return denied(() -> e.vouchers.create(staff, e.request(Voucher.Type.VIP, Voucher.Direction.IN, "Guest Ahmed", null, null)));
        });
        k.t("PRM-07", "Saved", () -> {
            Env e = new Env();
            User head = e.user(Role.HEAD_TRAFFIC);
            Voucher v = e.vouchers.create(head, e.request(Voucher.Type.VIP, Voucher.Direction.IN, "Guest Ahmed", null, null));
            return "Saved " + v.number;
        });
        k.t("PRM-08", "Denied for both traffic roles, nothing saved", () -> {
            Env e = new Env();
            for (Role r : new Role[] {Role.TRAFFIC_STAFF, Role.HEAD_TRAFFIC}) {
                User u = e.user(r);
                denied(() -> e.vouchers.create(u, e.request(Voucher.Type.SERVICE, Voucher.Direction.IN, "Guest Ahmed", "100", null)));
                denied(() -> e.vouchers.create(u, e.request(Voucher.Type.SERVICE, Voucher.Direction.IN, "Guest Ahmed", null, "50")));
            }
            eq(e.db.vouchers.size(), 0, "vouchers saved");
            return "4 attempts denied; vouchers saved: 0";
        });
        k.t("PRM-09", "Price and cost are empty", () -> {
            Env e = new Env();
            e.hotel(e.user(Role.OPS), "Guest Ahmed", "1500.50", "900");
            for (Role r : new Role[] {Role.TRAFFIC_STAFF, Role.HEAD_TRAFFIC}) {
                Voucher seen = e.vouchers.list(e.user(r)).get(0);
                ok(seen.price == null && seen.cost == null, r + " saw a price");
            }
            return "Traffic staff and head of traffic saw the voucher with no price and no cost";
        });
        k.t("PRM-10", "Price 1500.50 and cost 900.00 are shown", () -> {
            Env e = new Env();
            e.hotel(e.user(Role.OPS), "Guest Ahmed", "1500.50", "900");
            Voucher seen = e.vouchers.list(e.user(Role.OPS)).get(0);
            eq(seen.price.toPlainString(), "1500.50", "price");
            eq(seen.cost.toPlainString(), "900.00", "cost");
            return "Saw price " + seen.price + " and cost " + seen.cost;
        });
        k.t("PRM-11", "The stored voucher still has its price", () -> {
            Env e = new Env();
            e.hotel(e.user(Role.OPS), "Guest Ahmed", "1500.50", "900");
            Voucher copy = e.vouchers.list(e.user(Role.TRAFFIC_STAFF)).get(0);
            ok(copy.price == null && copy.cost == null && copy != e.db.vouchers.get(0), "the traffic user got the stored voucher or its prices");
            ok(e.db.vouchers.get(0).price != null && e.db.vouchers.get(0).cost != null, "stored voucher lost its price");
            return "Stored price " + e.db.vouchers.get(0).price + " unchanged after a traffic user looked";
        });
        k.t("PRM-12", "Denied", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.OPS), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            return denied(() -> e.partners.decide(e.user(Role.OPS), 1, true));
        });
        k.t("PRM-13", "Supplier is APPROVED", () -> {
            Env e = new Env();
            e.partners.addSupplier(e.user(Role.OPS), "Pyramids View Hotel", "Giza", "bank", "0233000003");
            e.partners.decide(e.user(Role.FINANCE), 1, true);
            eq(e.db.suppliers.get(0).status, Supplier.Status.APPROVED, "status");
            return "Status: " + e.db.suppliers.get(0).status;
        });
        k.t("PRM-14", "Both denied", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            denied(() -> e.acct.post(ops, "2026-11-20", "Test", java.util.List.of(
                    new AccountingService.LineInput("1101", "10", ""), new AccountingService.LineInput("3101", "", "10"))));
            return denied(() -> e.acct.trialBalance(ops, "", ""));
        });
        k.t("PRM-15", "Only the administrator passes; 8 roles are denied", () -> {
            Env e = new Env();
            int denies = 0;
            for (Role r : Role.values()) {
                User u = e.user(r);
                if (r == Role.ADMIN) {
                    e.ctx.need(u, Permission.VIEW_LOG);
                } else {
                    denied(() -> e.ctx.need(u, Permission.VIEW_LOG));
                    denies++;
                }
            }
            eq(denies, 8, "denied roles");
            return "Administrator allowed; " + denies + " other roles denied";
        });
        k.t("PRM-16", "Denied", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            e.hotel(ops, "Guest Ahmed", "100", "50");
            return denied(() -> e.vouchers.approve(ops, "H-0001"));
        });
        k.t("PRM-17", "Denied for the other user; allowed for the owner", () -> {
            Env e = new Env();
            User one = e.user("ops.one", Role.OPS);
            User two = e.user("ops.two", Role.OPS);
            e.vouchers.create(one, e.request(Voucher.Type.HOTEL, Voucher.Direction.IN, "Guest Ahmed", null, null));
            denied(() -> e.vouchers.setPrices(two, "H-0001", "100", "50"));
            e.vouchers.setPrices(one, "H-0001", "100", "50");
            return "ops.two denied; ops.one (the owner) saved the prices";
        });
        k.t("PRM-18", "Ops denied; Head of Ops, Head of Contracting and Admin can", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            for (int i = 0; i < 4; i++) {
                e.hotel(ops, "Guest Number" + i, "100", "50");
            }
            denied(() -> e.vouchers.delete(ops, "H-0001"));
            e.vouchers.delete(e.user(Role.HEAD_OPS), "H-0001");
            e.vouchers.delete(e.user(Role.HEAD_CONTRACTING), "H-0002");
            e.vouchers.delete(e.user(Role.ADMIN), "H-0003");
            return "Ops denied; 3 vouchers deleted by the two heads and the administrator";
        });
        k.t("PRM-19", "Head denied on restore; administrator restores", () -> {
            Env e = new Env();
            e.hotel(e.user(Role.OPS), "Guest Ahmed", "100", "50");
            User head = e.user(Role.HEAD_OPS);
            e.vouchers.delete(head, "H-0001");
            denied(() -> e.vouchers.restore(head, "H-0001"));
            e.vouchers.restore(e.user(Role.ADMIN), "H-0001");
            eq(e.vouchers.list(e.user(Role.OPS)).size(), 1, "visible vouchers");
            return "Head deleted it; head could not restore; administrator restored it";
        });
        k.t("PRM-20", "Sales logs 1 visit; finance denied", () -> {
            Env e = new Env();
            e.partners.addAgent(e.user(Role.SALES), "Nile Star Travel", "Cairo", "0227000001", "info@nilestar.example", "7.5");
            e.partners.logVisit(e.user(Role.SALES), 1);
            denied(() -> e.partners.logVisit(e.user(Role.FINANCE), 1));
            eq(e.db.agents.get(0).visits, 1, "visits");
            return "Visits: 1";
        });
        k.t("PRM-21", "A DENIED line with the username is in the log", () -> {
            Env e = new Env();
            User sales = e.user(Role.SALES);
            denied(() -> e.vouchers.list(sales));
            boolean found = e.db.log.stream().anyMatch(l -> l.action().equals("DENIED") && l.user().equals(sales.username));
            ok(found, "no DENIED line");
            return "Log has: DENIED by " + sales.username;
        });
    }
}
