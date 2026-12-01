package trivnix;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** A fresh temporary data folder with every service, for one test. Demo data only; real data is never touched. */
final class Env {
    static final String PASSWORD = "Fixture-Pass-2026x1";
    private static final String HASH = PasswordHasher.hash(PASSWORD);
    private static final List<Path> FOLDERS = new ArrayList<>();

    /** A clock the tests can move forward. */
    static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void plus(Duration d) {
            now = now.plus(d);
        }

        void set(Instant t) {
            now = t;
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new Clock() {
                @Override
                public ZoneId getZone() {
                    return zone;
                }

                @Override
                public Clock withZone(ZoneId z) {
                    return this;
                }

                @Override
                public Instant instant() {
                    return now;
                }
            };
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    final Path dir;
    final MutableClock clock;
    final Database db;
    final Context ctx;
    final AuthService auth;
    final UserService users;
    final PartnerService partners;
    final VoucherService vouchers;
    final AccountingService acct;

    Env() {
        this(newFolder(), new MutableClock(Instant.parse("2026-11-20T10:00:00Z")));
    }

    Env(Path dir, MutableClock clock) {
        this.dir = dir;
        this.clock = clock;
        this.db = new Database(dir);
        this.ctx = new Context(db, clock);
        this.auth = new AuthService(ctx);
        this.users = new UserService(ctx);
        this.partners = new PartnerService(ctx);
        this.vouchers = new VoucherService(ctx, partners);
        this.acct = new AccountingService(ctx);
    }

    /** The program is closed and started again on the same data folder. */
    Env restart() {
        return new Env(dir, clock);
    }

    /** One ready-made user per role (made without slow hashing). Signs in with Env.PASSWORD. */
    User user(Role role) {
        return user(role.name().toLowerCase().replace('_', '.') + ".user", role);
    }

    User user(String username, Role role) {
        for (User u : db.users) {
            if (u.username.equals(username)) {
                return u;
            }
        }
        User u = new User(username, role.label() + " Test", role, HASH, true, false);
        db.users.add(u);
        db.save();
        return u;
    }

    VoucherService.Request request(Voucher.Type type, Voucher.Direction dir, String client, String price, String cost) {
        return new VoucherService.Request(type, dir, client, 0, 0, "USD", price, cost, "");
    }

    Voucher hotel(User by, String client, String price, String cost) {
        return vouchers.create(by, request(Voucher.Type.HOTEL, Voucher.Direction.IN, client, price, cost));
    }

    private static Path newFolder() {
        try {
            Path p = Files.createTempDirectory("trivnix-test-");
            FOLDERS.add(p);
            return p;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static void cleanUp() {
        for (Path p : FOLDERS) {
            try (Stream<Path> walk = Files.walk(p)) {
                walk.sorted(Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
            } catch (IOException ignored) {
                // temporary folders are removed by the system anyway
            }
        }
    }
}
