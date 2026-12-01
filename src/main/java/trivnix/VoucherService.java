package trivnix;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Making, pricing, approving and deleting vouchers. Numbers are made here, never typed. */
public final class VoucherService {
    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    /** What the person typed. Prices stay as text until they are checked here. */
    public record Request(Voucher.Type type, Voucher.Direction direction, String client, int agentId, int supplierId,
                          String currency, String price, String cost, String notes) {
    }

    private final Context ctx;
    private final PartnerService partners;

    public VoucherService(Context ctx, PartnerService partners) {
        this.ctx = ctx;
        this.partners = partners;
    }

    public Voucher create(User user, Request r) {
        ctx.need(user, Permission.CREATE_VOUCHER);
        if (r.type() == null) {
            throw new ValidationException("Choose a voucher type.");
        }
        if (!user.role.voucherTypes().contains(r.type())) {
            denied(user, "voucher type " + r.type());              // this role may not make that kind of voucher
        }
        boolean traffic = user.role.isTraffic();
        if (traffic && (notBlank(r.price()) || notBlank(r.cost()))) {
            denied(user, "traffic price");                          // traffic roles never send prices
        }
        if (r.direction() == null) {
            throw new ValidationException("Choose IN or OUT.");
        }
        String client = Validator.text(r.client(), "The client name", 2, 80);
        String currency = traffic && !notBlank(r.currency()) ? "EGP" : Validator.currency(r.currency());
        String notes = Validator.text(r.notes() == null ? "" : r.notes(), "The notes", 0, 300);
        BigDecimal price = notBlank(r.price()) ? Validator.money(r.price(), "selling price", false) : null;
        BigDecimal cost = notBlank(r.cost()) ? Validator.money(r.cost(), "supplier cost", true) : null;
        if (r.agentId() != 0) {
            partners.agent(r.agentId());
        }
        if (r.supplierId() != 0) {
            Supplier s = ctx.db.suppliers.stream().filter(x -> x.id == r.supplierId()).findFirst().orElse(null);
            if (s == null || s.status != Supplier.Status.APPROVED) {
                throw new ValidationException("That supplier does not exist or is not approved yet.");
            }
        }

        // all checks passed: only now are numbers used up
        String number = r.type().prefix + String.format("%04d", ctx.db.nextCounter("voucher:" + r.type()));
        ZonedDateTime when = ZonedDateTime.now(ctx.clock.withZone(CAIRO));
        String yearMonth = when.format(DateTimeFormatter.ofPattern("yy/MM"));
        String fileNumber = "t" + r.direction() + "-" + yearMonth + "/"
                + String.format("%05d", ctx.db.nextCounter("file:" + r.direction() + ":" + yearMonth));
        Voucher v = new Voucher(nextId(), number, fileNumber, r.type(), r.direction(), client, r.agentId(), r.supplierId(),
                currency, price, cost, notes, traffic ? Voucher.Status.SUBMITTED : Voucher.Status.DRAFT,
                user.username, user.role, ctx.now(), false);
        ctx.db.vouchers.add(v);
        if (r.agentId() != 0) {
            partners.agent(r.agentId()).bookings++;
        }
        ctx.record(user.username, "VOUCHER_CREATED", number + " " + fileNumber);
        ctx.db.save();
        return v.viewFor(user.role);
    }

    /** A person can send their own draft for approval, never someone else's. */
    public void submit(User user, String number) {
        ctx.need(user, Permission.CREATE_VOUCHER);
        Voucher v = find(number, false);
        if (!v.createdBy.equals(user.username)) {
            denied(user, "submit " + v.number);
        }
        if (v.status != Voucher.Status.DRAFT) {
            throw new ValidationException("Only a draft can be sent for approval.");
        }
        v.status = Voucher.Status.SUBMITTED;
        ctx.record(user.username, "VOUCHER_SUBMITTED", v.number);
        ctx.db.save();
    }

    /** Operations adds the selling price and the supplier cost. Not allowed on a voucher another operations user made. */
    public void setPrices(User user, String number, String price, String cost) {
        ctx.need(user, Permission.SEE_PRICES);
        ctx.need(user, Permission.CREATE_VOUCHER);
        Voucher v = find(number, false);
        if (v.status == Voucher.Status.APPROVED) {
            throw new ValidationException("An approved voucher can no longer be changed.");
        }
        boolean head = user.role == Role.ADMIN || user.role == Role.HEAD_OPS || user.role == Role.HEAD_CONTRACTING;
        if (!head && !v.createdBy.equals(user.username) && !v.createdByRole.isTraffic()) {
            denied(user, "prices of " + v.number);
        }
        BigDecimal p = Validator.money(price, "selling price", false);
        BigDecimal c = Validator.money(cost, "supplier cost", true);
        v.price = p;
        v.cost = c;
        ctx.record(user.username, "VOUCHER_PRICED", v.number);
        ctx.db.save();
    }

    public void approve(User user, String number) {
        ctx.need(user, Permission.APPROVE_VOUCHER);
        Voucher v = find(number, false);
        if (v.status == Voucher.Status.APPROVED) {
            throw new ValidationException("This voucher is already approved.");
        }
        if (v.price == null || v.price.signum() <= 0) {
            throw new ValidationException("A voucher needs a selling price before it can be approved.");
        }
        v.status = Voucher.Status.APPROVED;
        ctx.record(user.username, "VOUCHER_APPROVED", v.number);
        ctx.db.save();
    }

    /** Heads and the administrator hide a voucher. Nothing is erased. */
    public void delete(User user, String number) {
        ctx.need(user, Permission.DELETE_VOUCHER);
        Voucher v = find(number, false);
        v.deleted = true;
        ctx.record(user.username, "VOUCHER_DELETED", v.number);
        ctx.db.save();
    }

    /** Only the administrator brings a deleted voucher back. */
    public void restore(User user, String number) {
        ctx.need(user, Permission.RESTORE_VOUCHER);
        Voucher v = find(number, true);
        v.deleted = false;
        ctx.record(user.username, "VOUCHER_RESTORED", v.number);
        ctx.db.save();
    }

    /** Copies for the screen: no price and no cost unless the role may see them. Deleted vouchers are left out. */
    public List<Voucher> list(User user) {
        ctx.need(user, Permission.VIEW_VOUCHERS);
        List<Voucher> out = new ArrayList<>();
        for (Voucher v : ctx.db.vouchers) {
            if (!v.deleted) {
                out.add(v.viewFor(user.role));
            }
        }
        return out;
    }

    public List<Voucher> listDeleted(User user) {
        ctx.need(user, Permission.RESTORE_VOUCHER);
        List<Voucher> out = new ArrayList<>();
        for (Voucher v : ctx.db.vouchers) {
            if (v.deleted) {
                out.add(v.viewFor(user.role));
            }
        }
        return out;
    }

    private Voucher find(String number, boolean deleted) {
        String key = number == null ? "" : number.strip();
        for (Voucher v : ctx.db.vouchers) {
            if (v.number.equalsIgnoreCase(key) && v.deleted == deleted) {
                return v;
            }
        }
        throw new ValidationException("There is no voucher with that number.");
    }

    private void denied(User user, String what) {
        ctx.record(user.username, "DENIED", what);
        ctx.db.save();
        throw new AccessDeniedException();
    }

    private int nextId() {
        int max = 0;
        for (Voucher v : ctx.db.vouchers) {
            max = Math.max(max, v.id);
        }
        return max + 1;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
