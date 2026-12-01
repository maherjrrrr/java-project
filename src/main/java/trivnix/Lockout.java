package trivnix;

/** Failed sign-ins for one username. Saved to disk, so restarting the program does not remove a lock. */
public final class Lockout {
    public final String key;
    public int failures;
    public long firstFailure;
    public long lockedUntil;

    public Lockout(String key, int failures, long firstFailure, long lockedUntil) {
        this.key = key;
        this.failures = failures;
        this.firstFailure = firstFailure;
        this.lockedUntil = lockedUntil;
    }

    String[] toRow() {
        return new String[] {key, String.valueOf(failures), String.valueOf(firstFailure), String.valueOf(lockedUntil)};
    }

    static Lockout fromRow(String[] r) {
        return new Lockout(r[0], Integer.parseInt(r[1]), Long.parseLong(r[2]), Long.parseLong(r[3]));
    }
}
