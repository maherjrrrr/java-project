package trivnix;

/** Signing in, the lock after wrong passwords, and changing a password. */
public final class AuthService {
    public static final int MAX_FAILURES = 5;
    public static final long LOCK_MILLIS = 15L * 60 * 1000;
    public static final String GENERIC_FAILURE = "Wrong username or password.";
    /** Checked when the username does not exist, so a wrong username takes as long as a wrong password. */
    private static final String DUMMY_HASH = PasswordHasher.hash("not-a-real-password-1");

    private final Context ctx;

    public AuthService(Context ctx) {
        this.ctx = ctx;
    }

    /** True while there is no user at all: the program asks for the first administrator. */
    public boolean needsSetup() {
        return ctx.db.users.isEmpty();
    }

    /** Works only once, on a fresh installation. */
    public User createFirstAdmin(String username, String fullName, String password) {
        if (!ctx.db.users.isEmpty()) {
            throw new AccessDeniedException();
        }
        String name = Validator.username(username);
        String person = Validator.personName(fullName);
        Validator.password(password, name);
        User admin = new User(name, person, Role.ADMIN, PasswordHasher.hash(password), true, false);
        ctx.db.users.add(admin);
        ctx.record(name, "SETUP", "first administrator created");
        ctx.db.save();
        return admin;
    }

    /**
     * Checks a username and password. Every failure gives the same message. After 5 wrong passwords in 15 minutes the
     * username is locked for 15 minutes, even for the right password. The lock is saved to disk.
     */
    public Session login(String usernameRaw, String password) {
        if (usernameRaw == null || usernameRaw.isBlank() || password == null || password.isEmpty()) {
            throw new ValidationException("Enter your username and your password.");   // not counted as an attempt
        }
        long now = ctx.now();
        String typed = usernameRaw.strip().toLowerCase();
        boolean validShape = typed.matches("^[a-z0-9._-]{3,30}$");
        String key = validShape ? typed : "(invalid)";
        ctx.db.lockouts.removeIf(l -> l.lockedUntil <= now && now - l.firstFailure > LOCK_MILLIS);   // forget old failures

        Lockout lock = findLockout(key);
        if (lock != null && lock.lockedUntil > now) {
            int minutes = (int) Math.ceil((lock.lockedUntil - now) / 60000.0);
            throw new LockedException(minutes);
        }
        if (lock != null && lock.lockedUntil != 0) {      // the lock has run out: start again
            lock.failures = 0;
            lock.firstFailure = 0;
            lock.lockedUntil = 0;
        }
        if (lock != null && lock.failures > 0 && now - lock.firstFailure > LOCK_MILLIS) {
            lock.failures = 0;
        }

        User user = validShape ? findUser(typed) : null;
        boolean passwordOk = PasswordHasher.verify(password, user == null ? DUMMY_HASH : user.passwordHash);
        if (user == null || !user.active || !passwordOk) {
            return failed(key, typed, lock, now);
        }

        if (lock != null) {
            ctx.db.lockouts.remove(lock);                 // a good sign-in clears earlier failures
        }
        if (PasswordHasher.needsUpgrade(user.passwordHash)) {
            user.passwordHash = PasswordHasher.hash(password);
        }
        ctx.record(user.username, "LOGIN", "signed in");
        ctx.db.save();
        return new Session(user, now);
    }

    private Session failed(String key, String typed, Lockout lock, long now) {
        Lockout l = lock;
        if (l == null) {
            l = new Lockout(key, 0, now, 0);
            ctx.db.lockouts.add(l);
        }
        if (l.failures == 0) {
            l.firstFailure = now;
        }
        l.failures++;
        boolean locked = l.failures >= MAX_FAILURES;
        if (locked) {
            l.lockedUntil = now + LOCK_MILLIS;
        }
        ctx.record(typed, "LOGIN_FAILED", locked ? "account locked" : "wrong username or password");
        ctx.db.save();
        if (locked) {
            throw new LockedException(15);
        }
        throw new AuthException(GENERIC_FAILURE);
    }

    /** The person changes their own password: the current one must be right, the new one must be strong and different. */
    public void changePassword(User user, String current, String next) {
        if (current == null || !PasswordHasher.verify(current, user.passwordHash)) {
            throw new ValidationException("The current password is not right.");
        }
        Validator.password(next, user.username);
        if (next.equals(current)) {
            throw new ValidationException("The new password must be different from the current one.");
        }
        user.passwordHash = PasswordHasher.hash(next);
        user.mustChangePassword = false;
        ctx.record(user.username, "PASSWORD_CHANGED", "");
        ctx.db.save();
    }

    /** The administrator removes a lock early. */
    public void resetLock(User admin, String username) {
        ctx.need(admin, Permission.MANAGE_USERS);
        String key = username == null ? "" : username.strip().toLowerCase();
        Lockout lock = findLockout(key);
        if (lock != null) {
            ctx.db.lockouts.remove(lock);
        }
        ctx.record(admin.username, "LOCK_RESET", key);
        ctx.db.save();
    }

    public boolean isLocked(String username) {
        Lockout lock = findLockout(username.strip().toLowerCase());
        return lock != null && lock.lockedUntil > ctx.now();
    }

    private Lockout findLockout(String key) {
        for (Lockout l : ctx.db.lockouts) {
            if (l.key.equals(key)) {
                return l;
            }
        }
        return null;
    }

    private User findUser(String username) {
        for (User u : ctx.db.users) {
            if (u.username.equals(username)) {
                return u;
            }
        }
        return null;
    }
}
