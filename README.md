# ATLAS: Advancing Traffic Lights Algorithm System

## Project Overview
ATLAS (Advancing Traffic Lights Algorithm System) is an intelligent, algorithm-driven traffic light simulator designed to improve urban road management. Motivated by the severe traffic congestion and road safety issues in major urban centers like Metro Manila, it explores replacing static traffic timers with green times calculated from traffic measurements.

ATLAS calculates a "Priority Score" for each phase from its vehicle queue length and average speed, then divides a fixed cycle's green time according to those scores. The aim is to reduce waiting time. That benefit has not been measured: ATLAS is a research prototype, its scoring model is experimental, and it does not control real signals.

## Current status

The scoring and timing logic works and can be used through the command-line interface (CLI). The desktop application is a shell: its window, panels and navigation work, but it does not simulate anything yet.

| Area | Status |
|---|---|
| Timing allocation, cycle timeline and cycle-state query | Implemented |
| D03 traffic scoring | Implemented, experimental and not validated |
| Interactive CLI | Implemented |
| Desktop shell: dashboard layout, collapsible panels, window densities, keyboard access | Implemented (M5.1) |
| Intersection and road rendering | Planned for M5.2 |
| Playback: Play, Restart, +1 s, Next phase and Speed | Planned for M5.3 |
| Scenario editing, road layouts and live analytics in the desktop app | Not implemented |
| JSON scenario files | Deferred to M6 |

## Build and run

You need a full JDK 21 or newer and Maven. The project targets Java 21. Run all commands from the repository root. Maven downloads JavaFX 21 for your operating system, so no separate JavaFX install is needed.

**Desktop app:**

~~~powershell
mvn javafx:run
~~~

This compiles the project if needed and opens the window. It is the only supported way to start the desktop app; running it with plain `java -cp` is not supported.

**CLI:**

~~~powershell
mvn clean test
java -cp target/classes atlas.cli.AtlasCLI
~~~

The CLI does not use JavaFX.

## Using the desktop app

The dashboard has a top bar, a simulation viewport, a status sidebar and a playback card. Two panels open and close independently:

- **Control Panel** ("Controls" button) opens on the left and shows the scenario inputs.
- **Analytics Studio** ("Analytics" button) opens along the bottom. While it is open, the sidebar shows a cycle summary instead of the phase allocation and scoring model cards.

The active buttons are Controls, Analytics and the Control Panel's Hide button. Scroll areas whose content overflows also respond to the mouse and keyboard. Scenario editing and playback controls are visible but disabled, and the viewport shows a placeholder. Values with no data source appear as "—", never as sample numbers. The sidebar's scoring card shows the real D03 defaults from `ScoringConfig`.

### Keyboard

| Keys | Action |
|---|---|
| Ctrl+1 | Open or close the Control Panel |
| Ctrl+2 | Open or close Analytics Studio |
| Tab / Shift+Tab | Move to the next or previous available control |
| Space | Activate the focused button |
| Arrow keys, Page Up / Page Down, Home / End | Scroll the focused scroll area |

A blue ring marks the focused control while you use the keyboard. A panel's scroll area can be reached with Tab only while its content does not fit, and a closed or closing panel is skipped. If you close a panel while the focus is inside it, the focus returns to that panel's button.

### Window sizes

The layout has three densities, chosen from the size of the window's content area. Sizes are in logical pixels, so display scaling is already included. For example, a maximized window on a 1920×1080 display at 125% scaling has about 1536×793 and uses Compact.

| | Regular | Compact | Constrained |
|---|---|---|---|
| Used from | 1400×900 | 1000×640 | anything smaller |
| Top bar height | 76 | 56 | 48 |
| Playback card height | 148 | 112 | 92 |
| Sidebar width | 320 | 272 | 240 |
| Control Panel width | 304 | 264 | 264 |
| Analytics Studio height | 218 | 160 | 140, shrinking to 100 if needed |

Both the width and the height must reach a density's limit. Changing density changes sizes and spacing only: nothing is scaled, and panel states, running animations and keyboard focus are kept. Regular and Compact are designed to show everything without scrolling. In Constrained, the panels and sidebar scroll when their content does not fit.

The app opens with 1440×900 of content if the whole window fits on the primary screen, and maximized otherwise. The smallest window is 1024×528 including its frame, or the usable screen area if that is smaller.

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

## Architecture

| Package | Role | May depend on |
|---|---|---|
| `atlas` | Scoring, allocation, cycle plan and cycle state | nothing else in the project |
| `atlas.cli` | Console interface | `atlas` |
| `atlas.ui` | JavaFX desktop interface | `atlas` |
| `atlas.baseline` | Historical formula, for comparison only | `atlas` |

The `atlas` package holds scoring (`ScoringConfig`, `TrafficObservation`, `SpeedSummary`, `SpeedDeficitScorer`, `ScoringMode`), allocation and results (`CyclePlan`, `PhaseInterval`, `CycleState`, `SignalState`), with no console dependency, for reuse by other interfaces. The `atlas.cli` package (`AtlasCLI`, `InputHandler`, `ResultFormatter`) handles the console and depends on `atlas`, never the reverse. The `atlas.baseline` package (`Phase`, `TrafficLightAlgorithm`) holds the historical formula for comparison; it depends on `atlas`, and neither `atlas` nor `atlas.cli` uses it.

The `atlas.ui` package is the only one that may use JavaFX, and no other package may depend on it. A test enforces both rules. For now it takes only the scoring defaults from `atlas`; it does not calculate scores or plans.

| In `atlas.ui` | Responsibility |
|---|---|
| `AtlasApp` | Starts the app: loads the fonts and dashboard, then sizes and shows the window |
| `DashboardController` | Connects the panel buttons, shortcuts, focus and density |
| `ControlPanelController`, `StatusSidebarController` | Control Panel's Hide button; sidebar cards |
| `PanelState` | Which panels are open |
| `PanelTransition`, `RevealPane` | The 250 ms panel animation, which can reverse midway |
| `WindowPolicy` | Density, opening size and minimum window; uses no JavaFX classes |

The views are FXML files in `src/main/resources/atlas/ui`, styled by `atlas.css`, which also holds the sizes for each density. The Inter font is bundled there with its license; if it cannot be loaded, the app uses the system font.

## Testing

~~~powershell
mvn clean verify                               # needs no display; graphical tests are skipped
mvn clean verify "-Datlas.ui.tests=true"       # all tests; needs a display
mvn test "-Datlas.ui.tests=true" "-Dtest=DensityUiTest"   # one graphical class
~~~

Keep the quotes in PowerShell. Graphical tests are off by default because they start JavaFX and open windows. They save screenshots to `target/ui-screenshots/`. `mvn clean` deletes that folder, so copy any screenshots you want to keep first.

On 2026-12-31, Oracle JDK 24.0.2 and Eclipse Temurin JDK 21.0.13.1 produced the same results on Windows 11 at commit `19ad437`: 198 passed and 61 skipped by default, and all 278 passed with graphical tests.

| Command | Tests run | Passed | Skipped | Failed |
|---|---|---|---|---|
| Default | 259 | 198 | 61 | 0 |
| With graphical tests | 278 | 278 | 0 | 0 |

The totals differ because JUnit counts a skipped parameterized test once, but counts every size it covers when it runs. The suite has 226 test methods: 133 for the domain, CLI and historical behavior, and 93 for the desktop app, of which 61 are graphical.

GitHub Actions runs `mvn clean verify` on Ubuntu with Java 21 for pushes and pull requests to `main`. It has no graphical tests, so run those locally after changing the desktop app.

### Desktop app coverage

- **No display needed:** package boundaries, panel state, density limits, window sizing, FXML files and their controllers, style classes, bundled fonts, and a check that no view contains an invented number.
- **Graphical:** layout at 18 window sizes in all four panel states, the approved 1440×900 geometry, cut-off text, the system-font fallback, animation and reversal, resizing across densities during an animation, shortcuts, Tab order, focus and startup focus.

### Domain, CLI and historical coverage

The legacy test package preserves the M1 calculation and its test-only Phase. The two baseline tests expect 145 and 122.5 seconds. The production allocator must return 120 seconds for the same two scenarios. Historical-formula tests keep the original scores, greens and timeline. D03 tests follow specifications T12-T14 and T19-T34; T34 is partial because there is no multi-cycle loop, so reading Q at the start of the cycle is documented but not tested. The remaining tests cover invalid data, a real Phase integration case, score extremes, both bounds, and 20,000 seeded property scenarios. CLI tests cover both input modes, non-zero speeds, field-level recovery, cancellation, six phases, repeated runs and end of input. Input tests check that the phase-count message follows the timing configuration. Timeline tests cover continuity, custom clearance, zero-length intervals and immutability. Formatter tests also run under a comma-decimal locale. Scoring-mode tests cover each mode, the fallback precedence and the rejection of inconsistent results. Cycle-state tests cover every green and clearance boundary of T12 and the neighboring doubles, the exclusive cycle end, invalid times, custom clearance, zero-length and inexact intervals, malformed plans and 2,000 seeded plans. All generated build files belong in target/.

## Known limitations

**Research**

- D03 is experimental and has not been validated against field data. No waiting-time reduction has been measured or proven.
- The repository covers one cycle at a time. It has no multi-cycle loop, vehicle movement model or live traffic input.

**Desktop app**

- It cannot load, edit or run a scenario, and it is not connected to the allocator. Use the CLI to calculate timings. No milestone has been set for enabling the scenario inputs.
- Launching the desktop app has been verified on Windows 11 with both Oracle JDK 24.0.2 and Eclipse Temurin JDK 21.0.13.1. Running it graphically on macOS or Linux is not yet verified, and the CI workflow does not open the window.
- On JDK 24, JavaFX 21 prints warnings about native access and `sun.misc.Unsafe` at startup. They do not stop the app and are deliberately not hidden.
- Content areas shorter than about 452 pixels are best effort: with Analytics Studio open, the viewport drops below its intended minimum height of 180. This mainly affects small screens at 150% scaling or more.
- The minimum window size is set from the primary screen at launch and is not updated if the window moves to a smaller screen.
- The first resize across a density limit after launch can pause briefly.
