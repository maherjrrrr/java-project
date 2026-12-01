package trivnix;

/** A signed-in person. It ends after 10 minutes without typing. */
public final class Session {
    public static final long IDLE_LIMIT_MILLIS = 10L * 60 * 1000;

    public final User user;
    private long lastActivity;

    public Session(User user, long now) {
        this.user = user;
        this.lastActivity = now;
    }

    public boolean expired(long now) {
        return now - lastActivity > IDLE_LIMIT_MILLIS;
    }

    public void touch(long now) {
        lastActivity = now;
    }
}
