package trivnix;

/** One account of the chart. A group account (postable = false) only collects the totals of its children. */
public final class Account {
    public final String code;
    public final String name;
    public final String parentCode;   // empty for a top-level account
    public final boolean postable;

    public Account(String code, String name, String parentCode, boolean postable) {
        this.code = code;
        this.name = name;
        this.parentCode = parentCode;
        this.postable = postable;
    }

    String[] toRow() {
        return new String[] {code, name, parentCode, String.valueOf(postable)};
    }

    static Account fromRow(String[] r) {
        return new Account(r[0], r[1], r[2], Boolean.parseBoolean(r[3]));
    }
}
