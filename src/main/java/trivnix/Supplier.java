package trivnix;

/** A hotel or transport firm Trivnix buys from. Only APPROVED suppliers can be used on a voucher. */
public final class Supplier {
    public enum Status { PENDING, APPROVED, REJECTED }

    public final int id;
    public String name;
    public String address;
    public String bankDetails;
    public String phone;
    public Status status;
    public String createdBy;

    public Supplier(int id, String name, String address, String bankDetails, String phone, Status status, String createdBy) {
        this.id = id;
        this.name = name;
        this.address = address;
        this.bankDetails = bankDetails;
        this.phone = phone;
        this.status = status;
        this.createdBy = createdBy;
    }

    /** A copy for showing on screen: bank details are private to finance and the administrator. */
    Supplier viewFor(Role role) {
        return new Supplier(id, name, address, role.can(Permission.APPROVE_SUPPLIER) ? bankDetails : "(hidden)", phone, status, createdBy);
    }

    String[] toRow() {
        return new String[] {String.valueOf(id), name, address, bankDetails, phone, status.name(), createdBy};
    }

    static Supplier fromRow(String[] r) {
        return new Supplier(Integer.parseInt(r[0]), r[1], r[2], r[3], r[4], Status.valueOf(r[5]), r[6]);
    }
}
