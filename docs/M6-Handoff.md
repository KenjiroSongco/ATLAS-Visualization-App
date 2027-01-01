# M6 · Waiting-time evaluation

## Results · 1 January 2027

**The default controller missed the 20% target.** Across 6,161 matched vehicles its mean wait rose by 2.40 s, from 44.08 s to 46.48 s. The reduction was **−5.44%**. All 135 runs drained by 1,084.80 s. Each controller completed all 1,952 balanced, 2,053 directional and 2,156 surge trips. Every run and phase ended with zero vehicles outside and zero on the road. No pairs were excluded.

Directional demand improved on all five seeds. Balanced demand improved on one and surge demand on none. The largest primary reduction for an individual seed was 19.25%. External wait averaged 0.017 s for both controllers. Almost all the difference came from low-speed time on the road.

### Sensitivity and speed loss

The first two numbers are seconds across the entire batch. The last four are reductions against the same fixed schedule in each group. A negative reduction means a longer wait.

| Controller | Mean | Max | Balanced | Directional | Surge | All |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Fixed | 44.08 | 184.72 | — | — | — | — |
| Historical | 46.78 | 239.90 | −10.86% | 10.70% | −19.76% | −6.14% |
| α = 0 | 46.82 | 239.65 | −10.88% | 10.44% | −19.70% | −6.22% |
| α = 0.25 | 46.56 | 238.76 | −10.59% | 10.67% | −18.52% | −5.64% |
| α = 0.5 | 46.48 | 238.13 | −10.58% | 10.83% | −18.13% | −5.44% |
| α = 0.75 | 46.58 | 237.65 | −10.82% | 10.49% | −18.25% | −5.68% |
| α = 1 | 46.59 | 237.26 | −10.75% | 10.45% | −18.31% | −5.70% |
| α = 0.5, 20% loss | 46.47 | 238.12 | −10.70% | 10.92% | −18.11% | −5.44% |
| α = 0.5, 100% loss | 46.82 | 239.65 | −10.88% | 10.44% | −19.70% | −6.22% |

The five ideal D03 settings spanned 0.34 s in pooled mean wait. None beat fixed timing overall. Dropping 20% of samples by probability changed the default mean by about 0.001 s. Complete loss reproduced every queue-only trip. These observations cover one loss model with accurate queue counts.

### Default D03 by phase

Each phase serves one approach. Counts are identical for both controllers. Waits and absolute green changes are in seconds. Green changes and reversals here describe D03.

| Approach | Trips | Fixed mean | Fixed max | D03 mean | D03 max | Reduction | Mean change | Max change | Reversal |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| North | 1838 | 41.72 | 143.32 | 28.68 | 96.03 | 31.24% | 16.23 | 35.98 | 82.08% |
| East | 1213 | 40.85 | 148.74 | 42.61 | 135.56 | −4.31% | 7.08 | 31.15 | 74.42% |
| South | 1830 | 48.84 | 184.72 | 52.69 | 155.17 | −7.89% | 12.98 | 35.98 | 90.43% |
| West | 1280 | 43.71 | 143.06 | 66.79 | 238.13 | −52.80% | 2.13 | 23.54 | 87.50% |

Across 121 complete D03 cycles, planned green averaged 38.61 s for North, 21.98 s for East, 23.02 s for South and 16.39 s for West. West received the 15 s minimum in 93 cycles. D03 samples queues at the same point in every cycle, when the first approach has waited longer since its previous green than the last approach. This is one possible explanation for the imbalance. A follow-up could rotate the phase order while keeping demand and timing rules fixed to test whether the imbalance follows position.

### Signal stability

Combine the absolute changes within each run and phase, weighting by the number of transitions. For reversal frequency divide total reversals by total eligible direction pairs. The fallback columns count affected cycles over observed cycles. The last column excludes the first cycle of every run.

| Controller | Mean change (s) | Max change (s) | Reversal | Fallback | After first |
| --- | ---: | ---: | ---: | ---: | ---: |
| Fixed | 0.00 | 0.00 | — | 0/135 | 0/120 |
| Historical | 9.30 | 35.77 | 82.70% | 15/136 | 0/121 |
| α = 0 | 9.42 | 35.87 | 83.87% | 15/136 | 0/121 |
| α = 0.25 | 9.47 | 35.94 | 84.23% | 15/136 | 0/121 |
| α = 0.5 | 9.60 | 35.98 | 83.02% | 15/136 | 0/121 |
| α = 0.75 | 9.72 | 36.68 | 83.65% | 15/135 | 0/120 |
| α = 1 | 9.80 | 36.79 | 83.28% | 15/135 | 0/120 |
| α = 0.5, 20% loss | 9.62 | 36.04 | 83.02% | 15/136 | 0/121 |
| α = 0.5, 100% loss | 9.42 | 35.87 | 83.87% | 135/136 | 120/121 |

With complete speed loss, one partial final cycle had no queued lane requiring a speed. It did not trigger fallback. High reversal rates describe frequent changes of direction. They alone cannot establish instability.

### Matched seeds

| Profile | Seed | Trips per controller | Fixed mean (s) | Default D03 mean (s) | Reduction |
| --- | ---: | ---: | ---: | ---: | ---: |
| balanced | 54 | 404 | 39.16 | 43.82 | −11.88% |
| balanced | 55 | 385 | 41.17 | 47.51 | −15.39% |
| balanced | 56 | 363 | 40.39 | 38.27 | 5.26% |
| balanced | 57 | 393 | 37.83 | 44.89 | −18.66% |
| balanced | 58 | 407 | 41.58 | 46.34 | −11.46% |
| directional | 54 | 419 | 45.59 | 42.11 | 7.63% |
| directional | 55 | 423 | 53.72 | 46.11 | 14.16% |
| directional | 56 | 423 | 51.19 | 41.33 | 19.25% |
| directional | 57 | 372 | 41.48 | 40.29 | 2.87% |
| directional | 58 | 416 | 47.29 | 43.96 | 7.03% |
| surge | 54 | 396 | 42.60 | 58.75 | −37.93% |
| surge | 55 | 451 | 47.43 | 49.85 | −5.09% |
| surge | 56 | 452 | 45.96 | 55.94 | −21.70% |
| surge | 57 | 441 | 39.10 | 49.17 | −25.77% |
| surge | 58 | 416 | 44.63 | 46.44 | −4.05% |

### Limits

This is a descriptive comparison for one synthetic intersection, phase order, vehicle mix, demand window and five seeds per profile. The traffic and driver parameters lack field calibration. The profiles reuse seed numbers. Multiple controllers sharing the same traffic do not add independent samples. The experiment measures whole-trip slow time and external wait, which can include pauses unrelated to signals. It cannot establish a real-world benefit or select an optimal α. No playback defaults changed.

## Protocol fixed before the experiment

The primary comparison is D03 at its existing default α = 0.5 with ideal sensors versus 25 s of green on each of four phases. A reduction of at least 20% meets the target for this synthetic batch. The other weights and sensor settings are sensitivity checks. Report increases as negative reductions.

Use Standard Urban, sequential North, East, South, West, City streets vehicles, and the usual turn shares. Each controller receives the same seeded demand, driver characteristics, lanes and routes. Shared vehicle physics determine discharge. Each plan has a 120 s budget with 5 s clearance per phase. Safety holds can extend elapsed time. The evaluator assigns 25 s to every fixed phase. The desktop's fixed repeating mode instead repeats its initial queue allocation.

| Profile | Starting queues N/E/S/W | Arrivals per hour N/E/S/W | Surge |
| --- | --- | --- | --- |
| Balanced | 6/6/6/6 | 360/360/360/360 | None |
| Directional | 10/3/10/3 | 600/180/600/180 | None |
| Surge | 6/6/6/6 | 360/360/360/360 | Triple the rate from 40 s up to 100 s |

Each profile uses seeds 54 through 58. Each seed has nine runs. Use a fixed schedule, the historical score, D03 with α of 0, 0.25, 0.5, 0.75 and 1, and two more runs of α = 0.5 with 20% and 100% loss of speed samples. The historical score uses the original queue weight of 0.8 and reference speed of 40 km/h. Compare scores using the same lane aggregation, signal order, safety rules and timing constraints.

### Waiting time and reporting

Include initial queues at time zero and every arrival before 900 s. Stop new arrivals at 900 s and drain until all trips exit or the run reaches 1,800 s from the start. Count external wait plus on-road time at or below 5 km/h. Stopped time is already part of the second interval. This measures time spent waiting or moving slowly across the whole trip. Discharge depends on traffic interactions even with identical driver parameters.

For each matched pair, divide each controller's total wait by the number of generated vehicles. Compute reduction as `100 × (fixed mean − candidate mean) / fixed mean`. Use unrounded values. For pooled results, sum the waits and counts across all five seeds in each profile, then across all three profiles. Each vehicle has equal weight. Show individual seed results alongside pooled results so variation is visible.

Report completion and outstanding counts for both controllers. Omit means and maxima for an incomplete or empty run. Omit a paired percentage if either run is incomplete, the cohorts differ or the fixed mean is zero. Withhold the pooled percentage if any required pair is ineligible. Run E01 and E02 before interpreting the results.

## Reproduce the experiment

Run in PowerShell from the repository root with JDK 21 and Maven. The commands assume the default Maven cache. Choose a new output directory for each run. Keep any exports you need outside `target` before running `mvn clean`.

~~~powershell
mvn test "-Dtest=EvaluationMetricsTest"
if ($LASTEXITCODE -ne 0) { throw "Evaluation checks failed" }
$gson = "$env:USERPROFILE\.m2\repository\com\google\code\gson\gson\2.13.2\gson-2.13.2.jar"
$batch = "src/main/resources/atlas/evaluation/m6-batch.json"
java -cp "target/classes;$gson" atlas.evaluation.EvaluationMain $batch target/m6-reproduction
~~~

The runner exits with 0 on success, 2 for a rejected input or destination, and 1 on an I/O failure. Discard a directory containing `INCOMPLETE.txt`. That marker indicates an interrupted export. A successful export can still include runs that reached their simulation deadline with traffic outstanding.

### Batch format

Copy [the supplied JSON](../src/main/resources/atlas/evaluation/m6-batch.json) for a new experiment. Version 1 accepts UTF-8 up to 1 MiB, at most 500 runs, unique seeds from 0 to 999999, observation times of 1–3600 seconds and deadlines from the observation time through 7200 seconds. Keep the road, phases and vehicle preset as shown. Give each scenario and controller a unique name in its list using 1–40 lowercase ASCII letters, digits or hyphens. Start with a letter or digit. The scenario name `all` is reserved.

* Set a starting queue of 0–60 and start and end rates of 0–3600 vehicles per hour on each approach. The seeded arrival process uses exponentially spaced candidates and accepts them in proportion to the rate. Rates interpolate over the first 120 seconds and then stay at the end rate. An optional surge adds 0–300% on all arms during one interval within those first 120 seconds.
* Put `FIXED` first. Add `HISTORICAL` or `D03` with distinct settings. Only D03 takes `alpha` (required, 0–1). Both responsive controllers accept integer `speedLossPercent` from 0 to 100, default 0.
* Each draw for sample loss depends on the seed, cycle, second and lane, independently of the traffic generator. The loss percentage is a probability. Queue counts and recorded vehicle motion stay observable.

### Read the exports

The directory contains the exact `batch.json` and six UTF-8 CSV files. Join by scenario and seed, then by vehicle ID or controller as applicable. Numbering for lanes, phases and cycles starts at 1. A blank numeric cell means the metric is undefined.

| File | Contents |
| --- | --- |
| `inputs.csv` | One shared vehicle list per scenario and seed with arrival times, routes, assigned lanes, vehicles and driver parameters |
| `trips.csv` | One row per generated vehicle per controller, including partial waits and status for unfinished trips |
| `runs.csv` | Counts, wait components, comparison status, end time and fallback frequency per run |
| `approaches.csv` | Phase-level counts, waits, comparisons, green variation and direction reversals |
| `cycles.csv` | Plans, elapsed time, clearance holds, completion and reasons for fallback per cycle and phase |
| `pooled.csv` | Vehicle-weighted results by scenario and across the whole batch |

The first adaptive plan uses queues alone. Missing speed for any queued lane also triggers whole-plan fallback. The historical comparison uses the same rule and substitutes zero speed on an empty lane with no samples. For each phase, combine 70% of the largest lane score with 30% of the lane mean. With α = 0 the score is always the queue, including when the fallback flag is set.

Count a cycle as soon as it has elapsed time, including a partial final cycle. Green variation measures changes in planned seconds, including zeros. Direction reversals compare successive nonzero changes, ignoring differences of at most 10⁻⁹ s. Fallback and reversal rates are fractions from 0 to 1. The reduction column uses percent.

## Independent review

* E01 and E02 passed before the batch ran. E01 yielded means of 50 s and 40 s and a 20% reduction. The empty sample and zero baseline cases suppressed the undefined values. E02 preserved counts and withheld the comparison with a backlog.
* A separate replay against the verified M5.10 binaries matched every generated input and all 12,322 fixed and primary D03 trip waits and exit times. The replay observed individual vehicles at 64 steps per second. It shares the underlying traffic model, so it checks fidelity to playback without validating the physics against real traffic.
* Recomputing the metrics from 55,449 trip records and 1,221 cycle plans confirmed the 540 approach summaries, 135 run summaries and all 36 pools. Complete speed loss and α = 0 yielded identical vehicle outcomes.
* A separate 1,000 s deadline check used the balanced and surge profiles with seeds 54 and 58. One pair completed, two finished only under D03, and one finished only under fixed timing. Only the complete pair received a percentage. All affected pools withheld it. This diagnostic is excluded from the primary batch.
* Windows 11, Temurin 21.0.13.1, Maven 3.10.3. Final isolated default verification passed 1,029 tests with 210 skipped. Graphical verification passed all 1,320 with no skips, including 79 new M6 cases. Both source comparisons passed. All 281 PNGs matched M5.10 byte for byte. The CLI sample covering both input modes also matched. M6 leaves the rendering code unchanged. Frame timings were last measured in [M5.10](M510-Handoff.md).

## Publication

At review, `feature/m6-evaluation` starts on the M5.8 merge `61f5acb` and contains unpublished M5.9 and M5.10 work. Preserve those changes when preparing commits. The M6 source delta adds the evaluation package and JSON batch, simulation support, four test classes and Gson 2.13.2. Keep the README and this handoff with the changes. Generated data in `target` is ignored and removed by a clean build.
