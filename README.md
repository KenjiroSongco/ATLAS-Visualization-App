# ATLAS: Advancing Traffic Lights Algorithm System

## Project Overview
ATLAS (Advancing Traffic Lights Algorithm System) is an intelligent, algorithm-driven traffic light simulator designed to improve urban road management. Built to address the severe traffic congestion and road safety issues prevalent in major urban centers like Metro Manila, this system replaces outdated, static traffic timers with dynamic, real-time algorithms. 

By calculating a dynamic "Priority Score" based on vehicle queue lengths and average movement speeds, ATLAS efficiently distributes green light time to the lanes that need it most, minimizing idle time and maximizing overall traffic flow.

## Current Development Phase
This repository houses the Phase 1 Minimum Viable Product (MVP). It is a Java-based Command-Line Interface (CLI) application built using Object-Oriented Programming principles to validate the core mathematical logic, priority scaling, and safety constraints of the ATLAS algorithm.

## Build and run

Build from the repository root with a full JDK 21 or newer and Maven. The project targets Java 21.

~~~powershell
mvn clean test
java -cp target/classes atlas.cli.AtlasCLI
~~~

## Using the CLI

The program opens a menu:

1. Simulate using traffic measurements (label, queue length and previous-cycle average speed per phase)
2. Simulate using explicit priority scores (label and score per phase)
3. View timing configuration (also shows the scoring settings)
4. Exit

Any number of simulations can be run in one session. An invalid value re-prompts for that field only. An empty label becomes `Phase N`; labels must be unique, ignoring case and outer whitespace. Typed speeds are treated as averages measured over the previous cycle. Leave the speed blank if it is unavailable, including for an empty queue. Traffic results say whether D03 scoring, configured queue-only scoring (alpha = 0) or queue-only fallback (with its reason) applied. Type `/cancel` at any scenario prompt to discard the scenario and return to the menu. End of input exits with status 0 at the menu and status 1 during a scenario.

Results list each phase's priority score and green time, a timeline (green start, green end, clearance end) in the order entered, and total green, clearance and cycle durations. Scores and durations are rounded to two decimals for display only, so shown rows may differ slightly from exact totals. Positive scores below 0.005 and scores of 1,000,000 or more use scientific notation.

For a four-phase demo choose 1, enter 4 phases named North, East, South and West with queue lengths 97, 1, 1, 1 and speed 0 for all. The expected green durations are 55, 15, 15 and 15 seconds. Four 5-second clearances bring the cycle to 120 seconds.

## Allocation and scoring

The score-only API is atlas.Allocator.allocate(List<ScoredPhase>, TimingConfig). It preserves input order and rejects blank or repeated labels (ignoring case and outer whitespace), negative or nonfinite scores, and infeasible timing settings. The default cycle lasts 120 seconds with 5 seconds of clearance per phase, a 15-second minimum and an 80-second maximum. This permits 2–6 phases.

For each round, distribute the remaining green budget in proportion to active scores. Normalize by the current maximum before summing. If every active score is zero, share the remainder equally. Compare the time needed to meet minima with the surplus above maxima. Freeze only the side with the larger violation, then repeat. If the difference is within 1e-9 seconds, clamp and finish. Final bounds and cycle duration are checked to 1e-6 seconds. Complexity is O(n²) time and O(n) memory.

### Traffic scoring (D03, experimental)

Traffic mode uses the Multiplicative Speed-Deficit Model. It has **not** been validated against field data, and this simulator has no measured wait-time benefit yet.

    D = 1 - min(V, V_ref) / V_ref
    P = Q * (1 + alpha * D)

Q is the queue at the start of the cycle and V the average speed in km/h. Defaults are V_ref = 40 and alpha = 0.5 (`atlas.ScoringConfig`; alpha from 0 to 1, where 0 gives P = Q). They are separate from the timing settings. The CLI shows them but cannot edit them. Both settings are displayed without rounding (at least two decimals, for example `0.125` or `35.75`).

If any phase with a positive queue has no speed, or there is no previous cycle, **every** phase scores P = Q. An empty queue scores 0 and may lack a speed. Invalid readings (negative, NaN, infinite) are rejected, never treated as missing. The CLI treats typed speeds as previous-cycle measurements, so the first-cycle case is reachable only through `SpeedDeficitScorer`.

`SpeedDeficitScorer.Result.mode()` says which behavior applied, so that any interface can report it without repeating the rule: `QUEUE_ONLY_FALLBACK` if there is any fallback reason (even when alpha = 0), otherwise `CONFIGURED_QUEUE_ONLY` when alpha = 0, otherwise `SPEED_DEFICIT`. The CLI only words the mode.

`atlas.SpeedSummary` pools per-second samples (every vehicle, stationary ones included) into V and reports expected, valid, empty and dropped samples. It is a Java API only; the CLI takes one average per phase. Coverage is not yet carried into scoring: `SpeedDeficitScorer` receives only the speed, so its result does not report coverage beside the score as D03 describes. That integration is deferred until sample input reaches the simulator. No coverage threshold has been chosen. `expectedSamples` rejects cycle lengths that are not whole seconds; green times stay fractional.

The original formula, 0.8*q + 0.2*min(40, v)/40, is kept in `atlas.baseline.Phase` and `atlas.baseline.TrafficLightAlgorithm` as a comparison baseline.

## Cycle state

`CyclePlan.stateAt(seconds)` says what the signals are doing at a time measured from the start of that cycle. It returns an immutable `atlas.CycleState`: the owning phase's index and `PhaseInterval`, a `SignalState` (`GREEN` or `CLEARANCE`), and the elapsed and remaining seconds of that green or clearance interval. `isGreen(index)` is true only for the owning phase while it is green.

With the four scores of specification T12:

~~~java
CyclePlan plan = CyclePlan.from(List.of(
        new ScoredPhase("North", 25), new ScoredPhase("East", 10),
        new ScoredPhase("South", 15), new ScoredPhase("West", 8)), TimingConfig.DEFAULT);

CycleState state = plan.stateAt(45.0);
state.signal();            // CLEARANCE
state.phase().label();     // "North", the phase whose green just ended
state.elapsedSeconds();    // 2.5
state.remainingSeconds();  // 2.5
state.isGreen(0);          // false: no phase is green during clearance
~~~

- Intervals are half-open: green is [greenStart, greenEnd) and clearance is [greenEnd, clearanceEnd). At exactly `greenEnd` the state is clearance; at exactly `clearanceEnd` the next phase is green.
- Zero-length intervals are never returned. With zero clearance, one green follows directly on the previous one.
- Negative times, NaN, infinities and times at or beyond `cycleSeconds()` throw `IllegalArgumentException`. `-0.0` counts as zero.
- A hand-built plan whose intervals leave gaps, overlap or run backwards throws `IllegalStateException`.
- Stored boundaries are compared exactly, with no rounding or tolerance. They are built by adding durations, so they can differ from decimal values in the last digits: take boundaries and the cycle length from the plan, not from `TimingConfig`.

The query covers one cycle and never wraps. Repeating cycles, and deciding when to compute the next plan from new traffic data, belong to the future playback controller, which does not exist yet.

## Decisions

- **D07 (input format): accepted.** Interactive console prompts are the primary input format, covering traffic measurements and explicit priority scores. JSON scenario files are deferred to M6.
- **D03 (scoring model): accepted 2026-12-29 as experimental.** Implemented in M4. It replaces the original formula in the CLI.
- **M4 choices (2026-12-29):** typed speeds count as previous-cycle averages; sample aggregation and coverage are API only; scoring defaults are viewable, not editable; fractional cycles are rejected only by `expectedSamples`; speed is prompted even for empty queues.

## Code layout

The `atlas` package holds scoring (`ScoringConfig`, `TrafficObservation`, `SpeedSummary`, `SpeedDeficitScorer`, `ScoringMode`), allocation and results (`CyclePlan`, `PhaseInterval`, `CycleState`, `SignalState`), with no console dependency, for reuse by other interfaces. The `atlas.cli` package (`AtlasCLI`, `InputHandler`, `ResultFormatter`) handles the console and depends on `atlas`, never the reverse. The `atlas.baseline` package (`Phase`, `TrafficLightAlgorithm`) holds the historical formula for comparison; it depends on `atlas`, and neither `atlas` nor `atlas.cli` uses it.

## Regression coverage

The legacy test package preserves the M1 calculation and its test-only Phase. The two baseline tests expect 145 and 122.5 seconds. The production allocator must return 120 seconds for the same two scenarios. Historical-formula tests keep the original scores, greens and timeline. D03 tests follow specifications T12-T14 and T19-T34; T34 is partial because there is no multi-cycle loop, so reading Q at the start of the cycle is documented but not tested. The remaining tests cover invalid data, a real Phase integration case, score extremes, both bounds, and 20,000 seeded property scenarios. CLI tests cover both input modes, non-zero speeds, field-level recovery, cancellation, six phases, repeated runs and end of input. Input tests check that the phase-count message follows the timing configuration. Timeline tests cover continuity, custom clearance, zero-length intervals and immutability. Formatter tests also run under a comma-decimal locale. Scoring-mode tests cover each mode, the fallback precedence and the rejection of inconsistent results. Cycle-state tests cover every green and clearance boundary of T12 and the neighboring doubles, the exclusive cycle end, invalid times, custom clearance, zero-length and inexact intervals, malformed plans and 2,000 seeded plans. The Maven suite has 133 JUnit test methods. All generated build files belong in target/.
