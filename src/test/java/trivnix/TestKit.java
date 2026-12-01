package trivnix;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A tiny test framework (no libraries): each test has an id from the catalogue, an expected result and a body that returns what really happened. */
final class TestKit {
    interface Body {
        String run() throws Exception;
    }

    record Result(String id, String group, String what, String expected, String actual, boolean pass) {
    }

    final Map<String, String[]> catalog = new LinkedHashMap<>();
    final List<Result> results = new ArrayList<>();

    TestKit() {
        for (String[] row : TestCatalog.ROWS) {
            catalog.put(row[0], new String[] {row[1], row[2]});
        }
    }

    /** Runs one test. A wrong result (AssertionError) or any unexpected exception is a FAIL with the reason as the actual result. */
    void t(String id, String expected, Body body) {
        String[] info = catalog.get(id);
        if (info == null) {
            throw new IllegalStateException("Test " + id + " is not in the catalogue");
        }
        String actual;
        boolean pass;
        try {
            actual = body.run();
            pass = true;
        } catch (AssertionError e) {
            actual = "FAILED: " + e.getMessage();
            pass = false;
        } catch (Exception e) {
            actual = "FAILED with " + e;
            pass = false;
        }
        results.add(new Result(id, info[0], info[1], expected, actual, pass));
    }

    // ---------- assertions ----------

    static void ok(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    static void eq(Object actual, Object expected, String what) {
        if (!java.util.Objects.equals(actual, expected)) {
            throw new AssertionError(what + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /** The action must be refused with a ValidationException. Returns its message. */
    static String refused(Runnable action) {
        try {
            action.run();
        } catch (ValidationException e) {
            return e.getMessage();
        } catch (RuntimeException e) {
            throw new AssertionError("expected a plain refusal but got " + e);
        }
        throw new AssertionError("was accepted but should have been refused");
    }

    /** The action must be refused because of the role. */
    static String denied(Runnable action) {
        try {
            action.run();
        } catch (AccessDeniedException e) {
            return "denied";
        } catch (RuntimeException e) {
            throw new AssertionError("expected 'not allowed' but got " + e);
        }
        throw new AssertionError("was allowed but should have been denied");
    }

    /** A sign-in must fail with an AuthException. Returns its message. */
    static String authFailure(Runnable action) {
        try {
            action.run();
        } catch (AuthException e) {
            return e.getMessage();
        }
        throw new AssertionError("sign-in worked but should have failed");
    }
}
