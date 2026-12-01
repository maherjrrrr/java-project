package trivnix;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Every check on what a person types lives here. A failed check throws ValidationException with a plain message. */
public final class Validator {
    public static final List<String> CURRENCIES = List.of("AED", "EGP", "EUR", "GBP", "KWD", "SAR", "USD");
    public static final BigDecimal MAX_MONEY = new BigDecimal("999999999.99");
    private static final Pattern USERNAME = Pattern.compile("^[a-z0-9._-]{3,30}$");
    private static final Pattern MONEY = Pattern.compile("^[0-9]{1,9}(\\.[0-9]{1,2})?$");
    private static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9]{6,15}$");
    private static final Pattern CODE = Pattern.compile("^[0-9]{1,10}$");
    private static final Pattern PERSON = Pattern.compile("^[\\p{L}][\\p{L} '.-]*$");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final Set<String> COMMON = Set.of("password1234", "password12345", "123456789012", "qwertyuiop12",
            "administrator1", "welcome12345", "letmein123456", "changeme1234", "iloveyou12345", "password123456");

    private Validator() {
    }

    /** Free text: trimmed, a length range, and no control characters (a tab or a line break counts as one). */
    public static String text(String raw, String what, int min, int max) {
        String s = raw == null ? "" : raw.strip();
        if (s.length() < min || s.length() > max) {
            throw new ValidationException(min == 0
                    ? what + " can have at most " + max + " characters."
                    : what + " must have " + min + " to " + max + " characters.");
        }
        for (int i = 0; i < s.length(); i++) {
            if (Character.isISOControl(s.charAt(i))) {
                throw new ValidationException(what + " cannot contain tabs, line breaks or other hidden characters.");
            }
        }
        return s;
    }

    /** A username is turned to lower case, then must be 3 to 30 of a-z 0-9 . _ - */
    public static String username(String raw) {
        String s = raw == null ? "" : raw.strip().toLowerCase();
        if (!USERNAME.matcher(s).matches()) {
            throw new ValidationException("A username has 3 to 30 characters: a-z, 0-9, dot, underscore or hyphen.");
        }
        return s;
    }

    /** Password rule: 12 to 128 characters, at least one letter and one digit, no hidden characters, not the username, not common. */
    public static void password(String pw, String username) {
        if (pw == null || pw.length() < 12 || pw.length() > 128) {
            throw new ValidationException("A password must have 12 to 128 characters.");
        }
        boolean letter = false;
        boolean digit = false;
        for (int i = 0; i < pw.length(); i++) {
            char c = pw.charAt(i);
            if (Character.isISOControl(c)) {
                throw new ValidationException("A password cannot contain tabs, line breaks or other hidden characters.");
            }
            letter |= Character.isLetter(c);
            digit |= Character.isDigit(c);
        }
        if (!letter || !digit) {
            throw new ValidationException("A password needs at least one letter and one digit.");
        }
        if (username != null && !username.isEmpty() && pw.toLowerCase().contains(username.toLowerCase())) {
            throw new ValidationException("A password cannot contain the username.");
        }
        if (COMMON.contains(pw.toLowerCase())) {
            throw new ValidationException("That password is too common. Choose another one.");
        }
    }

    /** A person's name: letters, spaces, apostrophe, dot, hyphen; no digits. */
    public static String personName(String raw) {
        String s = text(raw, "A name", 2, 80);
        if (!PERSON.matcher(s).matches()) {
            throw new ValidationException("A name can only have letters, spaces, apostrophes, dots and hyphens.");
        }
        return s;
    }

    /** Money: a plain number like 1500 or 1500.50. No comma, no sign, at most 2 decimals, at most 999999999.99. */
    public static BigDecimal money(String raw, String what, boolean zeroAllowed) {
        String s = raw == null ? "" : raw.strip();
        if (!MONEY.matcher(s).matches()) {
            throw new ValidationException("The " + what + " must be a number such as 1500 or 1500.50 (no commas, at most 2 decimals, not negative).");
        }
        BigDecimal value = new BigDecimal(s);
        if (!zeroAllowed && value.signum() == 0) {
            throw new ValidationException("The " + what + " must be more than zero.");
        }
        if (value.compareTo(MAX_MONEY) > 0) {
            throw new ValidationException("The " + what + " is too large.");
        }
        return value.setScale(2);
    }

    /** A real calendar date written yyyy-mm-dd, from 2000-01-01 to one year ahead. */
    public static LocalDate date(String raw, Clock clock) {
        String s = raw == null ? "" : raw.strip();
        LocalDate d;
        try {
            d = LocalDate.parse(s, DATE);
        } catch (RuntimeException e) {
            throw new ValidationException("Write the date as yyyy-mm-dd, for example 2026-11-30, and use a real day.");
        }
        if (d.isBefore(LocalDate.of(2000, 1, 1)) || d.isAfter(LocalDate.now(clock).plusYears(1))) {
            throw new ValidationException("The date must be between 2000-01-01 and one year from today.");
        }
        return d;
    }

    public static String email(String raw) {
        String s = text(raw, "The email", 3, 120);
        if (!EMAIL.matcher(s).matches()) {
            throw new ValidationException("That email address does not look right.");
        }
        return s;
    }

    /** Digits only, with an optional + at the start. Spaces and hyphens typed between digits are dropped. */
    public static String phone(String raw) {
        String s = raw == null ? "" : raw.strip().replace(" ", "").replace("-", "");
        if (!PHONE.matcher(s).matches()) {
            throw new ValidationException("A phone number has 6 to 15 digits (an optional + at the start).");
        }
        return s;
    }

    public static String currency(String raw) {
        String s = raw == null ? "" : raw.strip().toUpperCase();
        if (!CURRENCIES.contains(s)) {
            throw new ValidationException("Choose one of these currencies: " + String.join(", ", CURRENCIES) + ".");
        }
        return s;
    }

    public static String accountCode(String raw) {
        String s = raw == null ? "" : raw.strip();
        if (!CODE.matcher(s).matches()) {
            throw new ValidationException("An account code is digits only (up to 10).");
        }
        return s;
    }

    public static BigDecimal percentage(String raw) {
        String s = raw == null ? "" : raw.strip();
        if (!Pattern.compile("^[0-9]{1,3}(\\.[0-9]{1,2})?$").matcher(s).matches()) {
            throw new ValidationException("The percentage must be a number from 0 to 100 (at most 2 decimals).");
        }
        BigDecimal v = new BigDecimal(s);
        if (v.compareTo(new BigDecimal("100")) > 0) {
            throw new ValidationException("The percentage must be a number from 0 to 100 (at most 2 decimals).");
        }
        return v.setScale(2);
    }
}
