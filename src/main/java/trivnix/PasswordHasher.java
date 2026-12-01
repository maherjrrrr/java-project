package trivnix;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Passwords are never stored. We store "pbkdf2$rounds$salt$hash": a salted, slow hash. */
public final class PasswordHasher {
    public static final int ROUNDS = 120_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    public static String hash(String password) {
        return hash(password, ROUNDS);
    }

    /** Used by hash() and by the tests (to make a hash with fewer rounds, as an old data file would have). */
    public static String hash(String password, int rounds) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return "pbkdf2$" + rounds + "$" + Base64.getEncoder().encodeToString(salt) + "$"
                + Base64.getEncoder().encodeToString(derive(password, salt, rounds));
    }

    /** True only if the password matches. A damaged stored value never matches and never throws. */
    public static boolean verify(String password, String stored) {
        try {
            String[] parts = stored.split("\\$");
            if (parts.length != 4 || !parts[0].equals("pbkdf2")) {
                return false;
            }
            int rounds = Integer.parseInt(parts[1]);
            if (rounds < 1 || rounds > 5_000_000) {
                return false;
            }
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expected = Base64.getDecoder().decode(parts[3]);
            return MessageDigest.isEqual(expected, derive(password, salt, rounds)); // constant-time compare
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A hash made with fewer rounds than today's is replaced at the next successful sign-in. */
    public static boolean needsUpgrade(String stored) {
        try {
            return Integer.parseInt(stored.split("\\$")[1]) < ROUNDS;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static byte[] derive(String password, byte[] salt, int rounds) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, rounds, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Hashing is not available", e);
        }
    }
}
