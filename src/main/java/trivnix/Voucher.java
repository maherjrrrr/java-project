package trivnix;

import java.math.BigDecimal;

/** A booking document: a hotel stay, a service (transfer, visa...) or a VIP airport service. */
public final class Voucher {
    public enum Type {
        HOTEL("H-"), SERVICE("S-"), VIP("V-");

        public final String prefix;

        Type(String prefix) {
            this.prefix = prefix;
        }
    }

    public enum Direction { IN, OUT }

    public enum Status { DRAFT, SUBMITTED, APPROVED }

    public final int id;
    public final String number;
    public final String fileNumber;
    public final Type type;
    public final Direction direction;
    public String client;
    public int agentId;
    public int supplierId;
    public String currency;
    public BigDecimal price;   // selling price; null until someone adds it
    public BigDecimal cost;    // supplier cost; null until someone adds it
    public String notes;
    public Status status;
    public final String createdBy;
    public final Role createdByRole;
    public final long createdAt;
    public boolean deleted;

    public Voucher(int id, String number, String fileNumber, Type type, Direction direction, String client, int agentId,
                   int supplierId, String currency, BigDecimal price, BigDecimal cost, String notes, Status status,
                   String createdBy, Role createdByRole, long createdAt, boolean deleted) {
        this.id = id;
        this.number = number;
        this.fileNumber = fileNumber;
        this.type = type;
        this.direction = direction;
        this.client = client;
        this.agentId = agentId;
        this.supplierId = supplierId;
        this.currency = currency;
        this.price = price;
        this.cost = cost;
        this.notes = notes;
        this.status = status;
        this.createdBy = createdBy;
        this.createdByRole = createdByRole;
        this.createdAt = createdAt;
        this.deleted = deleted;
    }

    /** A COPY for showing on screen. People without SEE_PRICES get a copy with no price and no cost; the stored voucher is untouched. */
    Voucher viewFor(Role role) {
        boolean prices = role.can(Permission.SEE_PRICES);
        return new Voucher(id, number, fileNumber, type, direction, client, agentId, supplierId, currency,
                prices ? price : null, prices ? cost : null, notes, status, createdBy, createdByRole, createdAt, deleted);
    }

    String[] toRow() {
        return new String[] {String.valueOf(id), number, fileNumber, type.name(), direction.name(), client,
            String.valueOf(agentId), String.valueOf(supplierId), currency, price == null ? "" : price.toPlainString(),
            cost == null ? "" : cost.toPlainString(), notes, status.name(), createdBy, createdByRole.name(),
            String.valueOf(createdAt), String.valueOf(deleted)};
    }

    static Voucher fromRow(String[] r) {
        return new Voucher(Integer.parseInt(r[0]), r[1], r[2], Type.valueOf(r[3]), Direction.valueOf(r[4]), r[5],
                Integer.parseInt(r[6]), Integer.parseInt(r[7]), r[8], r[9].isEmpty() ? null : new BigDecimal(r[9]),
                r[10].isEmpty() ? null : new BigDecimal(r[10]), r[11], Status.valueOf(r[12]), r[13], Role.parse(r[14]),
                Long.parseLong(r[15]), Boolean.parseBoolean(r[16]));
    }
}
