# POC Guideline: Lettuce Type Removal vs. Spring Data Redis

## 1. Goal and Success Criteria

**Objective:** Find out whether Spring Data Redis (SDR) still compiles and runs when the legacy client-side-caching types (deprecated in Lettuce 7.8 via PR 3897) are removed from Lettuce 8.0.

**Setup:** One trimmed Lettuce 8.0 jar (working version name 8.0), run against the **latest patch of each maintained SDR line**. Only the SDR version changes between runs.

**SDR lines under test:** `main` (latest 4.x, primary target), `<3.5.x>`, `<4.0.x>`, `<4.1.x>`. *(Confirm the maintained lines against the support table at spring.io/projects/spring-data-redis before running.)*

**Success criteria:**
1. A trimmed Lettuce jar and an untrimmed baseline jar both build and install locally under distinct versions.
2. Each SDR line has baseline runs (untrimmed Lettuce) and a trimmed run, using identical commands.
3. Each SDR line gets one verdict:
   - **No impact:** compiles, and test outcomes match between baseline and trimmed.
   - **API break:** compile failure with the trimmed jar.
   - **Behavior break:** compiles, but a test outcome differs from baseline and the difference is confirmed as meaningful (see Section 4, step 6).
4. Results are reported as one table, one row per SDR line:

| SDR line | Baseline | Trimmed | Verdict | What fails (one line + reference) |
|---|---|---|---|---|
| `<line>` | pass/fail | pass/fail | no impact / API break / behavior break | source `file:line` for compile errors, or test class + method / input for runtime failures |

Failures that occur on both baseline and trimmed are pre-existing and are not blamed on the removals.

**Out of scope:** performance, publishing artifacts, other Spring modules.

## 2. Environment

- **JDK:** 17 for all builds.
- **Build tool:** Maven for both Lettuce and SDR, using the default `~/.m2`. The trimmed and baseline jars are isolated by their distinct version names.
- **Layout:** each SDR line is checked out in its own folder, next to the Lettuce folder:
  ```
  work/
    lettuce/            Lettuce checkout (also the source of the Redis docker setup)
    sdr-main/           SDR main
    sdr-3.5.x/          one folder per SDR line
    sdr-4.0.x/
    sdr-4.1.x/
    results/            see Section 6
  ```
- **Lettuce source:** `main` branch of the local checkout.
- **Redis:** started from the docker setup in the local Lettuce checkout, which includes standalone, sentinel and cluster.
  - Same Redis version and topologies for every run: `<version>`.
  - Reset between runs so no state carries over.

## 3. Removal Set

**What gets removed:** every class in `io.lettuce.core.support.caching`, all in one trimmed build (not one type per run).

| Type |
|---|
| `ClientSideCaching` |
| `CacheFrontend` |
| `CacheAccessor` |
| `MapCacheAccessor` |
| `RedisCache` |
| `DefaultRedisCache` |

The agent first lists the package and confirms it contains exactly these six. If there are others, it stops and asks.

**Removal includes:** the type sources, plus everything in the Lettuce checkout that references them (imports, usages in other classes, tests such as `ClientsideCachingIntegrationTests`, docs, examples).

**Reference handling:**
- **Mechanical** (remove and log): imports, test classes that exist only for these types, docs sections about them.
- **Needs a decision** (stop and ask): production code in a class that is not itself removed, test classes mixing caching and other tests, public signatures that mention a removed type. Each question states the file, the reference and the options.

Decisions are recorded so the same trimmed state can be rebuilt without asking again.

**Out of scope:** replacing the removed types with anything. Nothing is restored or reimplemented to make SDR work.

## 4. Execution Steps

**Once, for Lettuce**

1. Clone Lettuce `main` into `work/lettuce/` and record the commit SHA.
2. Build and install locally (default `~/.m2`) two jars. Both installs must succeed, including test compilation.
   - **Baseline:** untrimmed, installed as `8.0.0-BASELINE`.
   - **Trimmed:** Section 3 removals applied, installed as `8.0.0-TRIMMED`. Changes and decisions go to `removal-log.md` plus a patch file.
3. Start Redis (standalone, sentinel, cluster) from the docker setup in this checkout.

**Per SDR line** (`main` first, then each maintained branch)

3. Clone SDR into its own folder next to `lettuce/` (e.g. `work/sdr-3.5.x/`) and record the commit SHA.
4. **Coverage check:**
   - Find the SDR tests that exercise Lettuce.
   - Report which basic Lettuce scenarios are covered and which are missing compared with how SDR uses Lettuce (connections, commands, pooling, reactive, Pub/Sub, cluster, sentinel). Gaps stay in the report only. No new tests are written.
   - **Preflight:** confirm that the hosts and ports SDR's tests expect match the docker setup. If they don't, stop and report.
5. **Run SDR three times**, changing only the Lettuce version and leaving SDR source untouched: baseline, baseline again (flaky detection), then trimmed.
   - Verify the intended Lettuce jar is on the classpath each time (`mvn dependency:tree`).
   - **Version override:** if SDR's build doesn't let the Lettuce version be overridden directly because the Spring Boot BOM or the parent POM pins it, the agent investigates and uses the proper override method for that branch, and records which method it used.
6. **Compare and report:**
   - Compile error: **API break**.
   - **Test outcome differences:** compare outcomes test by test (class and method) between baseline and trimmed. A test that differs between the two baseline runs is flaky and excluded.
   - **Investigate each remaining difference** by cross-checking the logs of the trimmed run against the baseline test results (test output, stack traces, Redis and Lettuce log lines). Only a meaningful difference counts as a **behavior break**, for example `NoClassDefFoundError`, a missing feature, or changed results. A difference that is only noise (timing, ordering, ports) is reported but not counted as a break.
   - Same outcomes everywhere: **no impact**.
7. Repeat steps 3 to 6 for the next SDR line.

**Stop-and-report rule:** if a failure is environmental (Redis not reachable, build error unrelated to the removals), the agent stops and reports and doesn't work around it.

## 5. Agent Rules

1. SDR source is never changed. Only the Lettuce version is overridden.
2. Lettuce baseline and trimmed jars are installed to the local Maven repository only.
3. Nothing is published to any remote site.

## 6. Results Layout

One subfolder per SDR line, plus one for the Lettuce trimming:

```
work/results/
  lettuce/
    removal-log.md          every file deleted/edited and who decided
    trimmed.patch           the full change against the base commit
  sdr-main/                 (and sdr-3.5.x/, sdr-4.0.x/, sdr-4.1.x/ ...)
    coverage-check.md       Lettuce scenarios covered vs. missing
    baseline-run1/          test reports + build log
    baseline-run2/
    trimmed-run/
    verdict.md              verdict, plus one line + reference for what fails,
                            and the log cross-check for any test difference
  summary.md                one table, one row per SDR line
```
