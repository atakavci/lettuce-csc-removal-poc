package poc;

import java.util.Objects;
import java.util.concurrent.Callable;

/** Expectations used by the scenarios. A violated expectation is reported as {@code fail}. */
public final class Check {

    /** Thrown when an expectation of a scenario is not met. */
    public static final class Failed extends RuntimeException {

        Failed(String message) {
            super(message);
        }

    }

    /** A scenario body. */
    @FunctionalInterface
    public interface Body {

        void run() throws Exception;

    }

    public static void that(boolean condition, String what) {
        if (!condition) {
            throw new Failed("expected: " + what);
        }
    }

    public static void eq(Object expected, Object actual, String what) {
        if (!Objects.equals(expected, actual)) {
            throw new Failed(what + ": expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /** Expects {@code action} to throw an exception of (a subtype of) {@code type}, anywhere in the cause chain. */
    public static Throwable raises(Class<? extends Throwable> type, Callable<?> action, String what) {
        try {
            Object result = action.call();
            throw new Failed(what + ": expected " + type.getSimpleName() + " but the call returned <" + result + ">");
        } catch (Failed e) {
            throw e;
        } catch (Throwable t) {
            for (Throwable c = t; c != null; c = c.getCause()) {
                if (type.isInstance(c)) {
                    return t;
                }
                if (c.getCause() == c) {
                    break;
                }
            }
            throw new Failed(what + ": expected " + type.getSimpleName() + " but got " + Main.describe(t));
        }
    }

    /** Polls {@code condition} until it holds or {@code millis} passed. */
    public static void eventually(long millis, Callable<Boolean> condition, String what) throws Exception {
        long deadline = System.currentTimeMillis() + millis;
        while (true) {
            if (Boolean.TRUE.equals(condition.call())) {
                return;
            }
            if (System.currentTimeMillis() > deadline) {
                throw new Failed("not reached within " + millis + " ms: " + what);
            }
            Thread.sleep(25);
        }
    }

    private Check() {
    }

}
