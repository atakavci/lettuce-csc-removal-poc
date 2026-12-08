# Decisions and deviations from the guideline

[`guideline.md`](guideline.md) is the design guide as provided, unchanged. This file lists every point
where the execution differs from it or fills a gap, and who decided. The run was prepared and executed on
2026-12-08.

## Decided by the user

| # | Topic | Guideline says | Decision | Why |
|---|---|---|---|---|
| 1 | Redis environment (§2, §4 preflight) | Start Redis from the docker setup in the Lettuce checkout | Use SDR's own docker-compose setup, image pinned to `redis:8.6.2` for every line. `sdr-3.5.x` ships no compose file and uses the one from `sdr-4.0.x`. | SDR tests hard-code `127.0.0.1:6379` (plus replicas 6380/6381, an auth instance on 6382, sentinels on 26379–26381 watching 6379, a cluster on 7379–7382 and a unix socket) in a test resource. The Lettuce setup exposes its standalone instances on 6478–6491 and nothing on 6379, so the preflight would have stopped every line. |
| 2 | SDR revisions (§1 "latest patch" vs §4 "clone the line") | Both | Release tags only: `4.2.0`, `4.1.3`, `4.0.9`, `3.5.13`. `main` is not run. | `main` and every branch head are `-SNAPSHOT` builds whose parent is only on `repo.spring.io`, which was not reachable from the network the run was done on. Release tags resolve from Maven Central. `4.2.0` pins the same Lettuce (`7.8.0.RELEASE`) as `main` did on that day. |
| 3 | SDR lines (§1) | `main`, `3.5.x`, `4.0.x`, `4.1.x` | `4.2.x`, `4.1.x`, `4.0.x`, `3.5.x` | Support table on 2026-12-08: `4.2.x` exists (released 2026-11-30) and was missing; `3.5.x` is out of OSS support since 2026-06-30 but has commercial support until 2032, so it stays. |
| 4 | `ClientsideCachingIntegrationTests` (§3 "needs a decision") | Mixed test classes need a decision | Delete the whole class | It holds three tests for the removed types and two raw `CLIENT TRACKING` tests. Affects only `trimmed.patch`, not the jar. See [`../lettuce/removal-log.md`](../lettuce/removal-log.md). |
| 5 | Running containers on the same ports | — | The user stopped their other Redis test containers before the runs | Ports 6379–6382, 7379–7382 and 26379–26382 must be free. |

## Decided by the agent (announced before the run, not objected to)

| # | Topic | Decision | Why |
|---|---|---|---|
| 6 | Lettuce source (§2 "local checkout" vs §4 "clone") | Fresh clone of `redis/lettuce` `main`, pinned to commit `62da7d23283d`. | The local checkout was on a feature branch with uncommitted work. |
| 7 | Baseline does not compile | Added the verdict **pre-existing break**: baseline and trimmed fail to compile with the same errors, so the removal adds none, and no test could run. Backed by a static scan of the SDR source and an entry-by-entry diff of the two jars. | The guideline defines no verdict for this case, and it is what happened on every line: the SDR releases pin Lettuce 6.6 to 7.8 and Lettuce 8.0 has other breaking changes. |
| 8 | Test command | `./mvnw -B -ntp clean test -Pci -Djavadoc.offline-links.skip=true -Dlettuce=<version>` | SDR's own `make test` command plus the override. `-U` is dropped (nothing to update). See 9 for the javadoc property. |
| 9 | `-Djavadoc.offline-links.skip=true` | Passed to every run, baseline and trimmed alike. | With `-Pci`, SDR unpacks the javadoc jar of `lettuce-core` to link its own javadoc. The locally installed jars have no javadoc jar, so the first run failed before compiling. The property is the parent POM's own switch for that step and has no effect on compilation or tests. |
| 10 | Lettuce install | `./mvnw -B -ntp -DskipTests clean install` | Compiles production and test sources, as the guideline requires, without running Lettuce's own test suite. |
| 11 | Version override method | `-Dlettuce=<version>` | Every tested SDR line defines the Lettuce version as the `<lettuce>` property in its `pom.xml`; no BOM or parent pins it. Verified per run with `dependency:tree`. |
| 12 | Step numbering (§4) | "Repeat steps 3 to 6" is read as the per-line steps. | The guideline has two steps numbered 3. |
| 13 | Results layout (§6) | `results/` at the repository root holds a compact, path-free extract per run; raw build logs and surefire reports stay in the git-ignored `work/raw/`. `removal-log.md` and `trimmed.patch` live in `lettuce/`. | Raw output is large and contains local paths. Verdicts are computed from the compact files, so `make report` works on a fresh clone. |
| 14 | Kotlin compile failure on 3.5.x | Counted as a compile failure (a result), not as an environmental failure. | It is caused by Lettuce 8.0 being built with a newer Kotlin, with baseline and trimmed alike. |

## Not done

- `main` was not tested (decision 2). To add it where `repo.spring.io` is reachable, append `sdr-main=main`
  to `SDR_LINES` in [`../poc.lock`](../poc.lock).
- No test ran on any line (see [`../results/summary.md`](../results/summary.md)), so the guideline's
  test-by-test comparison, flaky detection and behaviour-break classification were never exercised by data.
  The scripts implement them; they will apply once a line compiles.
- Long-running tests (`-DrunLongTests=true`) and the `runtimehints` profile are not part of the command.
