package trivnix;

import static trivnix.TestKit.authFailure;
import static trivnix.TestKit.denied;
import static trivnix.TestKit.eq;
import static trivnix.TestKit.ok;
import static trivnix.TestKit.refused;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** AUTH-01..29 (signing in, locking, passwords, sessions) and USR-01..24 (creating and managing users). */
final class AuthTests {
    private static final String GOOD = "Strong-Pass-2026a";
    private static final String WRONG = "Wrong-Pass-2026z";

    private AuthTests() {
    }

    static void register(TestKit k) {
        authentication(k);
        users(k);
    }

    private static void wrongTimes(Env e, String username, int times) {
        for (int i = 0; i < times; i++) {
            try {
                e.auth.login(username, WRONG);
            } catch (AuthException expected) {
                // counted as a failed attempt
            }
        }
    }

    private static void authentication(TestKit k) {
        k.t("AUTH-01", "Setup is offered, the administrator is created, and signs in", () -> {
            Env e = new Env();
            ok(e.auth.needsSetup(), "setup should be needed on an empty installation");
            e.auth.createFirstAdmin("boss.admin", "Boss Admin", GOOD);
            Session s = e.auth.login("boss.admin", GOOD);
            eq(s.user.role, Role.ADMIN, "role");
            ok(!e.auth.needsSetup(), "setup should no longer be needed");
            return "Administrator created; sign-in worked; role " + s.user.role;
        });
        k.t("AUTH-02", "Message is exactly 'Wrong username or password.'", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String m = authFailure(() -> e.auth.login(u.username, WRONG));
            eq(m, AuthService.GENERIC_FAILURE, "message");
            return "Message: " + m;
        });
        k.t("AUTH-03", "Same message for an unknown user and for a wrong password", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String known = authFailure(() -> e.auth.login(u.username, WRONG));
            String unknown = authFailure(() -> e.auth.login("nobody.here", WRONG));
            eq(unknown, known, "message");
            return "Both gave: " + unknown;
        });
        k.t("AUTH-04", "Refused with a hint, and no failed attempt is counted", () -> {
            Env e = new Env();
            e.user(Role.OPS);
            String a = refused(() -> e.auth.login("", ""));
            String b = refused(() -> e.auth.login("ops.user", ""));
            String c = refused(() -> e.auth.login("   ", "x"));
            eq(e.db.lockouts.size(), 0, "recorded failures");
            return "Refused 3 times (" + a + "); recorded failures: 0";
        });
        k.t("AUTH-05", "Generic wrong-username message, nothing breaks", () -> {
            Env e = new Env();
            e.user(Role.OPS);
            String m1 = authFailure(() -> e.auth.login("ops.user' OR '1'='1", "x' OR '1'='1"));
            String m2 = authFailure(() -> e.auth.login("admin\"; DROP TABLE users;--", WRONG));
            eq(m1, AuthService.GENERIC_FAILURE, "message 1");
            eq(m2, AuthService.GENERIC_FAILURE, "message 2");
            return "Both gave: " + m1;
        });
        k.t("AUTH-06", "Generic message, quick, no crash", () -> {
            Env e = new Env();
            String m = authFailure(() -> e.auth.login("a".repeat(10_000), WRONG));
            eq(m, AuthService.GENERIC_FAILURE, "message");
            return "Gave: " + m;
        });
        k.t("AUTH-07", "Generic message, nothing breaks, nothing odd is stored", () -> {
            Env e = new Env();
            String m = authFailure(() -> e.auth.login("ops\u0000.user\n\r\t\u001b[31m", WRONG));
            eq(m, AuthService.GENERIC_FAILURE, "message");
            for (Lockout l : e.db.lockouts) {
                ok(l.key.chars().noneMatch(Character::isISOControl), "a control character was stored");
            }
            return "Gave: " + m + "; no control characters stored";
        });
        k.t("AUTH-08", "Each of the 4 attempts gives the generic message", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            List<String> messages = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                messages.add(authFailure(() -> e.auth.login(u.username, WRONG)));
            }
            for (String m : messages) {
                eq(m, AuthService.GENERIC_FAILURE, "message");
            }
            ok(!e.auth.isLocked(u.username), "should not be locked after 4 attempts");
            return "4 generic messages; not locked";
        });
        k.t("AUTH-09", "5th wrong attempt: 'Too many wrong attempts. Try again in 15 minutes.'", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 4);
            String m = authFailure(() -> e.auth.login(u.username, WRONG));
            eq(m, "Too many wrong attempts. Try again in 15 minutes.", "message");
            return m;
        });
        k.t("AUTH-10", "Locked message even with the right password", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 5);
            String m = authFailure(() -> e.auth.login(u.username, Env.PASSWORD));
            ok(m.startsWith("Too many wrong attempts"), "message was " + m);
            return m;
        });
        k.t("AUTH-11", "Another user signs in normally", () -> {
            Env e = new Env();
            User ops = e.user(Role.OPS);
            User fin = e.user(Role.FINANCE);
            wrongTimes(e, ops.username, 5);
            Session s = e.auth.login(fin.username, Env.PASSWORD);
            eq(s.user.username, fin.username, "user");
            return fin.username + " signed in while " + ops.username + " was locked";
        });
        k.t("AUTH-12", "After a restart the user is still locked", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 5);
            Env again = e.restart();
            String m = authFailure(() -> again.auth.login(u.username, Env.PASSWORD));
            ok(m.startsWith("Too many wrong attempts"), "message was " + m);
            return "New program on the same folder: " + m;
        });
        k.t("AUTH-13", "Still locked at 14 minutes", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 5);
            e.clock.plus(Duration.ofMinutes(14));
            String m = authFailure(() -> e.auth.login(u.username, Env.PASSWORD));
            ok(m.contains("in 1 minute."), "message was " + m);
            return "After 14 minutes: " + m;
        });
        k.t("AUTH-14", "Signs in after 15 minutes and 1 second", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 5);
            e.clock.plus(Duration.ofMinutes(15).plusSeconds(1));
            Session s = e.auth.login(u.username, Env.PASSWORD);
            eq(s.user.username, u.username, "user");
            return "Signed in 15 minutes 1 second after the lock";
        });
        k.t("AUTH-15", "Only 1 failure is counted after the pause", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 4);
            e.clock.plus(Duration.ofMinutes(16));
            authFailure(() -> e.auth.login(u.username, WRONG));
            eq(e.db.lockouts.size(), 1, "records");
            eq(e.db.lockouts.get(0).failures, 1, "failures");
            return "4 old failures forgotten; now counted: 1";
        });
        k.t("AUTH-16", "No failures remain after a good sign-in", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 3);
            e.auth.login(u.username, Env.PASSWORD);
            eq(e.db.lockouts.size(), 0, "records");
            return "3 failures cleared by one good sign-in";
        });
        k.t("AUTH-17", "The user can sign in at once", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            wrongTimes(e, u.username, 5);
            ok(e.auth.isLocked(u.username), "should be locked first");
            e.auth.resetLock(e.user(Role.ADMIN), u.username);
            e.auth.login(u.username, Env.PASSWORD);
            return "Locked, then reset by the administrator, then signed in";
        });
        k.t("AUTH-18", "Stored value starts with pbkdf2$ and holds no password text", () -> {
            Env e = new Env();
            e.auth.createFirstAdmin("boss.admin", "Boss Admin", GOOD);
            String stored = e.db.users.get(0).passwordHash;
            ok(stored.startsWith("pbkdf2$" + PasswordHasher.ROUNDS + "$"), "format was " + stored);
            ok(!stored.contains(GOOD), "password text found in the hash");
            String file = Files.readString(e.dir.resolve("users.tsv"));
            ok(!file.contains(GOOD), "password text found in the file");
            return "Stored: " + stored.substring(0, 28) + "...";
        });
        k.t("AUTH-19", "Two different hashes, both verify", () -> {
            String a = PasswordHasher.hash(GOOD);
            String b = PasswordHasher.hash(GOOD);
            ok(!a.equals(b), "hashes were equal");
            ok(PasswordHasher.verify(GOOD, a) && PasswordHasher.verify(GOOD, b), "hash did not verify");
            return "Hashes differ; both verify";
        });
        k.t("AUTH-20", "After sign-in the stored hash uses today's rounds and still works", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            u.passwordHash = PasswordHasher.hash(Env.PASSWORD, 1000);
            ok(PasswordHasher.needsUpgrade(u.passwordHash), "old hash should need an upgrade");
            e.auth.login(u.username, Env.PASSWORD);
            ok(!PasswordHasher.needsUpgrade(u.passwordHash), "hash was not upgraded");
            ok(u.passwordHash.startsWith("pbkdf2$" + PasswordHasher.ROUNDS), "rounds not updated");
            e.auth.login(u.username, Env.PASSWORD);
            return "1000 rounds replaced by " + PasswordHasher.ROUNDS + "; password still works";
        });
        k.t("AUTH-21", "No match, no crash, generic message", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String[] broken = {"garbage", "", "pbkdf2$abc$x$y", "pbkdf2$1000$@@@$@@@", "pbkdf2$1$2$3$4", "pbkdf2$-5$AAAA$AAAA"};
            for (String b : broken) {
                ok(!PasswordHasher.verify(Env.PASSWORD, b), "verified a damaged hash: " + b);
                u.passwordHash = b;
                e.db.lockouts.clear();     // each damaged hash starts without earlier failures
                eq(authFailure(() -> e.auth.login(u.username, Env.PASSWORD)), AuthService.GENERIC_FAILURE, "message");
            }
            return broken.length + " damaged hashes: none matched, none crashed";
        });
        k.t("AUTH-22", "Username is in the log; the password is nowhere", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String secret = "Secret-Wrong-Pass-77";
            authFailure(() -> e.auth.login(u.username, secret));
            boolean found = e.db.log.stream().anyMatch(l -> l.action().equals("LOGIN_FAILED") && l.user().equals(u.username));
            ok(found, "no LOGIN_FAILED line with the username");
            ok(e.db.log.stream().noneMatch(l -> l.detail().contains(secret) || l.user().contains(secret)), "password in the log");
            ok(!Files.readString(e.dir.resolve("log.tsv")).contains(secret), "password in the log file");
            return "Log line: LOGIN_FAILED " + u.username + "; password absent from memory and file";
        });
        k.t("AUTH-23", "Generic message even with the right password", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            u.active = false;
            String m = authFailure(() -> e.auth.login(u.username, Env.PASSWORD));
            eq(m, AuthService.GENERIC_FAILURE, "message");
            return m;
        });
        k.t("AUTH-24", "Valid at 9 minutes, expired at 11 minutes", () -> {
            Env e = new Env();
            Session s = new Session(e.user(Role.OPS), e.clock.millis());
            e.clock.plus(Duration.ofMinutes(9));
            ok(!s.expired(e.clock.millis()), "expired too early");
            e.clock.plus(Duration.ofMinutes(2));
            ok(s.expired(e.clock.millis()), "did not expire");
            return "9 minutes idle: valid; 11 minutes idle: expired";
        });
        k.t("AUTH-25", "Refused once a user exists", () -> {
            Env e = new Env();
            e.auth.createFirstAdmin("boss.admin", "Boss Admin", GOOD);
            String m = denied(() -> e.auth.createFirstAdmin("second.admin", "Second Admin", GOOD));
            eq(e.db.users.size(), 1, "users");
            return "Second administrator " + m + "; users: 1";
        });
        k.t("AUTH-26", "Refused with a plain message", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String m = refused(() -> e.auth.changePassword(u, WRONG, "Another-Pass-2026b"));
            return m;
        });
        k.t("AUTH-27", "Refused with a plain message", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String m = refused(() -> e.auth.changePassword(u, Env.PASSWORD, Env.PASSWORD));
            return m;
        });
        k.t("AUTH-28", "Old password refused, new password accepted", () -> {
            Env e = new Env();
            User u = e.user(Role.OPS);
            String next = "Another-Pass-2026b";
            e.auth.changePassword(u, Env.PASSWORD, next);
            authFailure(() -> e.auth.login(u.username, Env.PASSWORD));
            e.auth.login(u.username, next);
            return "Old password refused, new password signs in";
        });
        k.t("AUTH-29", "The session says the password must be changed; after the change it does not", () -> {
            Env e = new Env();
            User admin = e.user(Role.ADMIN);
            e.users.create(admin, "new.hire", "New Hire", Role.OPS, "Temporary-Pass-2026c");
            Session s = e.auth.login("new.hire", "Temporary-Pass-2026c");
            ok(s.user.mustChangePassword, "should have to change");
            e.auth.changePassword(s.user, "Temporary-Pass-2026c", "Chosen-Pass-2026d");
            ok(!s.user.mustChangePassword, "should be free now");
            return "mustChangePassword true at first sign-in, false after the change";
        });
    }

    private static void users(TestKit k) {
        k.t("USR-01", "Refused with a plain message", () -> {
            Env e = new Env();
            return refused(() -> e.users.create(e.user(Role.ADMIN), "ab", "Test Person", Role.OPS, GOOD));
        });
        k.t("USR-02", "Accepted", () -> {
            Env e = new Env();
            e.users.create(e.user(Role.ADMIN), "abc", "Test Person", Role.OPS, GOOD);
            return "Username 'abc' accepted";
        });
        k.t("USR-03", "Accepted", () -> {
            Env e = new Env();
            e.users.create(e.user(Role.ADMIN), "a".repeat(30), "Test Person", Role.OPS, GOOD);
            return "Username of 30 characters accepted";
        });
        k.t("USR-04", "Refused", () -> {
            Env e = new Env();
            return refused(() -> e.users.create(e.user(Role.ADMIN), "a".repeat(31), "Test Person", Role.OPS, GOOD));
        });
        k.t("USR-05", "Both refused", () -> {
            Env e = new Env();
            User admin = e.user(Role.ADMIN);
            refused(() -> e.users.create(admin, "ab cd", "Test Person", Role.OPS, GOOD));
            return refused(() -> e.users.create(admin, "ab$cd", "Test Person", Role.OPS, GOOD));
        });
        k.t("USR-06", "Stored as omar.ops", () -> {
            Env e = new Env();
            User u = e.users.create(e.user(Role.ADMIN), "Omar.OPS", "Omar Test", Role.OPS, GOOD);
            eq(u.username, "omar.ops", "stored username");
            return "Typed Omar.OPS, stored " + u.username;
        });
        k.t("USR-07", "Refused", () -> {
            Env e = new Env();
            User admin = e.user(Role.ADMIN);
            refused(() -> e.users.create(admin, "omár", "Test Person", Role.OPS, GOOD));
            return refused(() -> e.users.create(admin, "عمر123", "Test Person", Role.OPS, GOOD));
        });
        k.t("USR-08", "Refused", () -> refused(() -> Validator.password("Abcdefgh123", "someone")));
        k.t("USR-09", "Accepted", () -> {
            Validator.password("Abcdefghij12", "someone");
            return "12-character password with letters and digits accepted";
        });
        k.t("USR-10", "Refused", () -> refused(() -> Validator.password("839402718305", "someone")));
        k.t("USR-11", "Refused", () -> refused(() -> Validator.password("abcdefghijklmn", "someone")));
        k.t("USR-12", "Refused", () -> refused(() -> Validator.password("omar.ops-Pass1234", "omar.ops")));
        k.t("USR-13", "Refused", () -> refused(() -> Validator.password("Password1234", "someone")));
        k.t("USR-14", "128 accepted, 129 refused", () -> {
            String base = "Aa1";
            Validator.password(base + "x".repeat(125), "someone");
            String m = refused(() -> Validator.password(base + "x".repeat(126), "someone"));
            return "128 characters accepted; 129 refused: " + m;
        });
        k.t("USR-15", "Refused", () -> refused(() -> Validator.password("Abcdefgh\u0007ijk123", "someone")));
        k.t("USR-16", "Refused", () -> {
            Env e = new Env();
            return refused(() -> e.users.create(e.user(Role.ADMIN), "omar.two", "Omar 2", Role.OPS, GOOD));
        });
        k.t("USR-17", "Accepted", () -> {
            Env e = new Env();
            User u = e.users.create(e.user(Role.ADMIN), "pat.obrien", "Pat O'Brien", Role.OPS, GOOD);
            return "Name saved as: " + u.fullName;
        });
        k.t("USR-18", "Refused", () -> {
            Env e = new Env();
            User admin = e.user(Role.ADMIN);
            e.users.create(admin, "same.user", "First Person", Role.OPS, GOOD);
            return refused(() -> e.users.create(admin, "SAME.user", "Second Person", Role.OPS, GOOD));
        });
        k.t("USR-19", "Refused", () -> {
            Env e = new Env();
            User admin = e.user(Role.ADMIN);
            e.users.create(admin, "first.user", "Same Person", Role.OPS, GOOD);
            return refused(() -> e.users.create(admin, "second.user", "same person", Role.OPS, GOOD));
        });
        k.t("USR-20", "Refused", () -> {
            Env e = new Env();
            return refused(() -> e.users.create(e.user(Role.ADMIN), "weak.pass", "Weak Pass", Role.OPS, "password1234"));
        });
        k.t("USR-21", "Every other role is denied", () -> {
            Env e = new Env();
            int count = 0;
            for (Role r : Role.values()) {
                if (r == Role.ADMIN) {
                    continue;
                }
                User who = e.user(r);
                denied(() -> e.users.create(who, "x" + who.username.replace('.', '-'), "Some Person", Role.OPS, GOOD));
                count++;
            }
            eq(count, 8, "roles checked");
            return count + " roles denied";
        });
        k.t("USR-22", "Refused with a plain message", () -> {
            Env e = new Env();
            User admin = e.user(Role.ADMIN);
            return refused(() -> e.users.setActive(admin, admin.username, false));
        });
        k.t("USR-23", "Refused, still an administrator", () -> {
            Env e = new Env();
            User admin = e.user(Role.ADMIN);
            String m = refused(() -> e.users.setRole(admin, admin.username, Role.OPS));
            eq(admin.role, Role.ADMIN, "role");
            return m;
        });
        k.t("USR-24", "Refused with a plain message", () -> {
            Env e = new Env();
            return refused(() -> e.users.setActive(e.user(Role.ADMIN), "nobody.at.all", false));
        });
    }
}
