package trivnix;

/** One line of the activity log: who did what, and when. Never holds a password. */
public record LogEntry(long time, String user, String action, String detail) {
    String[] toRow() {
        return new String[] {String.valueOf(time), user, action, detail};
    }

    static LogEntry fromRow(String[] r) {
        return new LogEntry(Long.parseLong(r[0]), r[1], r[2], r[3]);
    }
}
