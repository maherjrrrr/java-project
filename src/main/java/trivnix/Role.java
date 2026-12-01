package trivnix;

import java.util.EnumSet;
import java.util.Set;

/** The nine kinds of user. What each one may do is decided here and nowhere else. */
public enum Role {
    ADMIN("Admin"),
    FINANCE("Finance"),
    HEAD_FINANCE("Finance Manager"),
    HEAD_OPS("Head of Operations"),
    HEAD_CONTRACTING("Head of Contracting"),
    OPS("Operations"),
    HEAD_TRAFFIC("Head of Traffic"),
    TRAFFIC_STAFF("Traffic Staff"),
    SALES("Sales");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Is this role allowed this permission? A switch expression: one answer per role. */
    public boolean can(Permission p) {
        return switch (this) {
            case ADMIN -> true;
            case FINANCE, HEAD_FINANCE -> switch (p) {
                case POST_ENTRY, VIEW_REPORTS, MANAGE_ACCOUNTS, APPROVE_SUPPLIER, ADD_SUPPLIER,
                     VIEW_SUPPLIERS, ADD_AGENT, VIEW_AGENTS, VIEW_VOUCHERS, SEE_PRICES -> true;
                default -> false;
            };
            case HEAD_OPS, HEAD_CONTRACTING -> switch (p) {
                case CREATE_VOUCHER, VIEW_VOUCHERS, SEE_PRICES, APPROVE_VOUCHER, DELETE_VOUCHER,
                     ADD_SUPPLIER, VIEW_SUPPLIERS, VIEW_AGENTS -> true;
                default -> false;
            };
            case OPS -> switch (p) {
                case CREATE_VOUCHER, VIEW_VOUCHERS, SEE_PRICES, ADD_SUPPLIER, VIEW_SUPPLIERS, VIEW_AGENTS -> true;
                default -> false;
            };
            case HEAD_TRAFFIC, TRAFFIC_STAFF -> p == Permission.CREATE_VOUCHER || p == Permission.VIEW_VOUCHERS;
            case SALES -> p == Permission.ADD_AGENT || p == Permission.VIEW_AGENTS || p == Permission.LOG_VISIT;
        };
    }

    /** Which voucher types this role may create. A switch statement with one branch per group of roles. */
    public Set<Voucher.Type> voucherTypes() {
        Set<Voucher.Type> types = EnumSet.noneOf(Voucher.Type.class);
        switch (this) {
            case ADMIN, HEAD_OPS, HEAD_CONTRACTING, OPS -> types.addAll(EnumSet.allOf(Voucher.Type.class));
            case HEAD_TRAFFIC -> types.addAll(EnumSet.of(Voucher.Type.SERVICE, Voucher.Type.VIP));
            case TRAFFIC_STAFF -> types.add(Voucher.Type.SERVICE);
            default -> { /* the other roles create no vouchers */ }
        }
        return types;
    }

    public boolean isTraffic() {
        return this == HEAD_TRAFFIC || this == TRAFFIC_STAFF;
    }

    public static Role parse(String text) {
        try {
            return valueOf(text);
        } catch (IllegalArgumentException e) {
            throw new DataFileException("A stored role is not valid.", e);
        }
    }
}
