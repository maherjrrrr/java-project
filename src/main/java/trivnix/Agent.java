package trivnix;

import java.math.BigDecimal;

/** A travel agency that books through Trivnix for its guests. */
public final class Agent {
    public final int id;
    public String name;
    public String area;
    public String phone;
    public String email;
    public BigDecimal percentage;
    public int bookings;
    public int visits;
    public String createdBy;

    public Agent(int id, String name, String area, String phone, String email, BigDecimal percentage, int bookings, int visits, String createdBy) {
        this.id = id;
        this.name = name;
        this.area = area;
        this.phone = phone;
        this.email = email;
        this.percentage = percentage;
        this.bookings = bookings;
        this.visits = visits;
        this.createdBy = createdBy;
    }

    String[] toRow() {
        return new String[] {String.valueOf(id), name, area, phone, email, percentage.toPlainString(),
            String.valueOf(bookings), String.valueOf(visits), createdBy};
    }

    static Agent fromRow(String[] r) {
        return new Agent(Integer.parseInt(r[0]), r[1], r[2], r[3], r[4], new BigDecimal(r[5]),
                Integer.parseInt(r[6]), Integer.parseInt(r[7]), r[8]);
    }
}
