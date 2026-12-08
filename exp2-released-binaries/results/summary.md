# Experiment 2 summary: released SDR binaries with swapped Lettuce jars

One application, compiled once per SDR release, run with four Lettuce jars. `pinned` is the Lettuce version the SDR release declares (control).

## Releases whose binaries run on Lettuce 8.0

Every scenario that passes with the pinned Lettuce also passes with Lettuce 8.0. These are the releases the comparison is meant for.

| SDR release (pinned Lettuce) | Scenarios | pinned pass | baseline pass (run1 / run2) | trimmed pass | Baseline vs trimmed differences | Verdict |
|---|---|---|---|---|---|---|
| [`4.2.0`](sdr-4.2.0/comparison.md) (`7.8.0.RELEASE`) | 60 | 60 | 60 / 60 | 60 | 0 | no impact |
| [`4.1.3`](sdr-4.1.3/comparison.md) (`7.5.2.RELEASE`) | 60 | 60 | 60 / 60 | 60 | 0 | no impact |

## Releases that are not binary compatible with Lettuce 8.0

These binaries call Lettuce methods that 8.0 no longer has, so some scenarios fail on 8.0 with or without the removal. That is expected and unrelated to the removed types; the rows are kept to show that baseline and trimmed still behave identically.

| SDR release (pinned Lettuce) | Scenarios | pinned pass | baseline pass (run1 / run2) | trimmed pass | Baseline vs trimmed differences | Verdict |
|---|---|---|---|---|---|---|
| [`4.0.9`](sdr-4.0.9/comparison.md) (`6.8.2.RELEASE`) | 60 | 60 | 54 / 54 | 54 | 0 | no impact |
| [`3.5.13`](sdr-3.5.13/comparison.md) (`6.6.0.RELEASE`) | 60 | 60 | 54 / 54 | 54 | 0 | no impact |

A scenario that fails with the baseline jar fails without anything being removed, so it is a Lettuce 8.0 effect and is not blamed on the removal.

## Scenarios that pass with the pinned Lettuce but not with Lettuce 8.0

- `4.2.0`: none
- `4.1.3`: none
- `4.0.9`: 6 — `ops.keys`, `reactive.keys-scan`, `config.from-redis-uri`, `config.from-sentinel-uri`, `cluster.keys-scan`, `spring.cache-manager`
- `3.5.13`: 6 — `ops.keys`, `reactive.keys-scan`, `config.from-redis-uri`, `config.from-sentinel-uri`, `cluster.keys-scan`, `spring.cache-manager`

