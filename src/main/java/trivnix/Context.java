package trivnix;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/** What every service shares: the data, the clock, and the activity log. Also the one place a permission is checked. */
public final class Context {
    private static final int MAX_LOG = 5000;

    public final Database db;
    public final Clock clock;

    public Context(Database db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    public long now() {
        return clock.millis();
    }

    /** Adds a line to the activity log. Hidden characters in the text are replaced so nobody can forge a log line. */
    public void record(String user, String action, String detail) {
        db.log.add(new LogEntry(now(), clean(user, 40), action, clean(detail, 160)));
        while (db.log.size() > MAX_LOG) {
            db.log.remove(0);
        }
    }

    /** Throws AccessDeniedException (and logs the attempt) unless this person's role has the permission. */
    public void need(User user, Permission p) {
        if (user == null || !user.role.can(p)) {
            record(user == null ? "?" : user.username, "DENIED", String.valueOf(p));
            db.save();
            throw new AccessDeniedException();
        }
    }

    public List<LogEntry> recentLog(int count) {
        int from = Math.max(0, db.log.size() - count);
        return new ArrayList<>(db.log.subList(from, db.log.size()));
    }

    private static String clean(String s, int max) {
        StringBuilder b = new StringBuilder();
        String text = s == null ? "" : s;
        for (int i = 0; i < text.length() && b.length() < max; i++) {
            char c = text.charAt(i);
            b.append(Character.isISOControl(c) ? '?' : c);
        }
        return b.toString();
    }
}
