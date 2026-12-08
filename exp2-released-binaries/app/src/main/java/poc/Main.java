package poc;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * Runs every registered scenario once and writes one line per scenario to a TSV file:
 * {@code id <TAB> status <TAB> millis <TAB> detail <TAB> description}.
 * <p>
 * Status is {@code pass}, {@code fail} (an expectation of the scenario was not met), {@code error} (the scenario threw,
 * including linkage errors such as {@code NoSuchMethodError}), {@code timeout}, or {@code info} (a fact about the
 * classpath, not a check). The exit code is 0 whenever the run completed, whatever the scenario outcomes are.
 * <p>
 * usage: {@code java -cp ... poc.Main <results.tsv>} with optional {@code -Dscenarios=<regex>} and the endpoint
 * properties listed in {@link Env}.
 */
public final class Main {

    private static final int TIMEOUT_SECONDS = Integer.getInteger("scenario.timeout.seconds", 40);

    public static void main(String[] args) throws Exception {

        Path out = Path.of(args.length > 0 ? args[0] : "results.tsv");
        Pattern filter = Pattern.compile(System.getProperty("scenarios", ".*"));

        List<String[]> rows = new ArrayList<>();
        Classpath.facts().forEach((k, v) -> rows.add(new String[] { k, "info", "0", v, "" }));

        Scenarios.registerAll();
        int pass = 0, notPass = 0;
        for (Scenarios.Scenario scenario : Scenarios.ALL) {
            if (!filter.matcher(scenario.id()).matches()) {
                continue;
            }
            String status;
            String detail = "";
            long start = System.nanoTime();
            ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "scenario-" + scenario.id());
                t.setDaemon(true);
                return t;
            });
            Future<?> future = executor.submit(() -> {
                scenario.body().run();
                return null;
            });
            try {
                future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                status = "pass";
            } catch (TimeoutException e) {
                future.cancel(true);
                status = "timeout";
                detail = "no result after " + TIMEOUT_SECONDS + "s";
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                status = cause instanceof Check.Failed ? "fail" : "error";
                detail = describe(cause);
            } finally {
                executor.shutdownNow();
            }
            long millis = (System.nanoTime() - start) / 1_000_000;
            if ("pass".equals(status)) {
                pass++;
            } else {
                notPass++;
            }
            rows.add(new String[] { scenario.id(), status, Long.toString(millis), detail, scenario.description() });
            System.out.printf("%-8s %-52s %6d ms  %s%n", status, scenario.id(), millis, detail);
        }

        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out, StandardCharsets.UTF_8))) {
            for (String[] row : rows) {
                w.println(String.join("\t", row));
            }
        }
        System.out.printf("%d scenarios: %d pass, %d not pass -> %s%n", pass + notPass, pass, notPass, out);
        System.exit(0); // client resources of failed scenarios may still hold non-daemon threads
    }

    /** Exception chain on one line: {@code Type: message <- CauseType: message}. */
    static String describe(Throwable t) {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        for (Throwable c = t; c != null && depth < 5; c = c.getCause(), depth++) {
            if (depth > 0) {
                sb.append(" <- ");
            }
            sb.append(c.getClass().getName());
            if (c.getMessage() != null) {
                sb.append(": ").append(c.getMessage());
            }
            if (c.getCause() == c) {
                break;
            }
        }
        String s = sb.toString().replaceAll("[\\t\\r\\n]+", " ");
        return s.length() > 500 ? s.substring(0, 500) + "..." : s;
    }

    private Main() {
    }

}
