# ATLAS: Advancing Traffic Lights Algorithm System

## Project Overview
ATLAS (Advancing Traffic Lights Algorithm System) is an intelligent, algorithm-driven traffic light simulator designed to improve urban road management. Motivated by the severe traffic congestion and road safety issues in major urban centers like Metro Manila, it explores replacing static traffic timers with green times calculated from traffic measurements.

ATLAS calculates a "Priority Score" for each phase from its vehicle queue length and average speed, then divides a fixed cycle's green time according to those scores. The aim is to reduce waiting time. ATLAS is a research prototype with an experimental scoring model. It does not control real signals.

## Current status

The CLI calculates timing plans. The desktop app opens on a navigable Standard Urban intersection. Press **Play** to run the T12 demo with passenger cars, working signals and a 120-second timeline.

The [M6 synthetic experiment](docs/M6-Handoff.md) missed the 20% reduction target. Across 6,161 matched vehicles, mean wait was 44.08 s with fixed timing and 46.48 s with default D03. Only the directional profile improved on average.

| Area | Status |
|---|---|
| Timing allocation, cycle timeline and cycle-state query | Implemented |
| D03 traffic scoring | Implemented, experimental and not validated |
| Interactive CLI | Implemented |
| Desktop shell: dashboard layout, collapsible panels, window densities, keyboard access | Implemented (M5.1) |
| Intersection, zoom, pan and reset | Implemented (M5.2) |
| Single-cycle signal playback | Implemented (M5.3) |
| Seeded straight-through passenger traffic | Demonstration (M5.4) |
| Shared lanes, protected turns, lane changes and extended clearance | Demonstration (M5.5) |
| Road, signal, vehicle and demand editors with seeded playback | Implemented (M5.6) |
| Fixed repeating and adaptive cycles for applied roads | Implemented (M5.7), experimental |
| Analytics Studio for applied roads | Implemented (M5.8) |
| Workspace: replay, marks, selecting and following vehicles | Implemented (M5.9) |
| [Stabilization and M6 handoff](docs/M510-Handoff.md) | Windows verification and known limitations (M5.10) |
| Measurement inputs in the Control Panel | Not implemented |
| [Headless waiting-time evaluation](docs/M6-Handoff.md) | JSON scenario batches, paired comparisons and CSV exports (M6) |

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

**Waiting-time experiment**

Follow the [M6 instructions](docs/M6-Handoff.md#reproduce-the-experiment) to run the [example batch](src/main/resources/atlas/evaluation/m6-batch.json) without a display. The evaluator takes a JSON file and an output directory. The interactive CLI and desktop app keep their existing inputs.

## Using the desktop app

The dashboard has a top bar, a simulation viewport, a status sidebar and a playback card. Two panels open and close independently:

- **Control Panel** ("Controls" button) opens on the left and shows the scenario inputs.
- **Analytics Studio** ("Analytics" button) opens along the bottom. It has values while an applied road runs. While it is open, the sidebar shows a cycle summary instead of the phase allocation and scoring model cards.

Scroll the wheel over the road to zoom from 1× to 4×. The point under the pointer stays in place until the camera reaches a boundary. Drag with the primary mouse button while zoomed in. Double-click to reset. The view keeps its zoom and centre when you resize the window or toggle a panel. Tab to the intersection for keyboard navigation.

### Run the traffic demo

The opening view has two lanes in each direction. **Play** switches to a four-way junction with one inbound and one outbound lane per arm. Each approach gets its own green in clockwise order. Watch the brake lights as cars queue at a red signal. Vehicles already crossing finish their movement during clearance.

| Control | Effect |
|---|---|
| Play / Pause | Start or freeze the simulation. Play again after completion to replay the same traffic. |
| Restart | Return to time zero and pause. |
| +1 s | Pause and advance one simulated second, stopping at 120 s. |
| Next phase | Pause at the next green, or at the end of the last phase. |
| Speed | Cycle through 1×, 2× and 4×. The traffic at a given simulation time stays the same. |

The allocator uses fixed T12 scores of 25, 10, 15 and 8. Seed 12 determines the illustrative initial queues and arrivals. The scores influence how many cars arrive on each arm. The demo does not infer scores from the moving cars or evaluate waiting-time reductions. At 120 seconds the lights remain red and the scene freezes, including any remaining queues.

The sidebar shows the plan's scores and green durations. Queue measurements and Analytics Studio values remain blank in both demos. To see a signal change quickly, press **Restart**, then **Speed** until it reads **4x**, then **Play**. North turns yellow about 11 real seconds later.

### Try the advanced intersection

Select **Advanced demo**, then **Play**. Switching demos pauses at the beginning of the selected cycle and keeps your camera, panels and speed. Switch it off to return to T12.

Watch the east and west approaches during the first few seconds for lane changes. The inside lane allows straight and left movements. The outside lane allows straight and right movements. Round lights serve straight and right traffic. Arrow lights serve protected left turns. **Next phase** jumps to the next group, including any wait for vehicles to clear.

The four groups run in order, north/south straight and right, north/south left, east/west straight and right, then east/west left. The initial queues determine the plan once. A car waiting for another movement can block the cars behind it even on green.

- **Grouped demand (O-03).** Each group's score counts distinct eligible cars in the initial queues. Counting stops at the first blocked or incompatible car in each lane. These are queue-only scores. The experimental D03 defaults do not determine this plan.
- **Clearance (O-07).** The plan budgets 120 seconds including three seconds of yellow and two of all-red per phase. A slow car demonstrates what happens when the junction is still occupied. The timeline waits on all-red until the last committed car's rear clears. The elapsed time and cycle duration include the extra wait. Later greens keep their allocation.

### Build and run a scenario

Open **Road layouts** on the top bar. Opening the editor pauses traffic. The centre shows a live preview with dashed paths for the selected arm. The right column lists problems to resolve before applying changes.

1. On **Road**, start with Residential, Standard urban, Dedicated turns, Major intersection or Asymmetric. The asymmetric preset has three lanes each way north–south and one each way east–west. Select an arm to edit its inbound and outbound lanes. Lane 1 is nearest the centre line. Choose which turns each lane permits and the outbound lane for each turn.
2. Pick a phase scheme. For custom timing groups, assign every allowed movement to one of 2–6 phases. The editor checks coverage, conflicting movements and whether the cycle can fit the phases.
3. On **Vehicles**, choose a preset or enter whole percentages totalling 100. Try **Major intersection** with **All types with buses**. On tighter roads, follow the advice about lane width and corner radius.
4. On **Demand**, set the starting queue, arrival rates and turn percentages for each arm. Rates change linearly between the two hourly values. The surge adds a percentage during the chosen time window. Keep the same settings and seed to reproduce the traffic.
5. Select **Apply changes**, then **Run applied road**. **Restart** returns to the beginning. Running the same paused scenario resumes it. Applying a changed configuration starts a new run when you select **Run applied road**.

**Undo changes** restores the last applied configuration. Closing the editor keeps the draft for this session. The road editor shares space with Controls and Analytics. The measurement fields in Controls remain inactive.

Each vehicle starts in a lane that permits its route. Vehicles waiting outside a full approach enter as space becomes available. Unless you choose **Adaptive**, the initial eligible queues determine one timing plan, following the same grouping and clearance rules as the advanced demo. Lane changes are demonstrated in **Advanced demo**.

### Repeat or adapt the cycle

While an applied road is running, the playback card offers three modes. Changing the mode returns to time zero and pauses. It keeps the speed, camera and panels. Select **Play** to continue.

| Mode | When a cycle ends |
|---|---|
| Single cycle (default) | Playback stops. |
| Fixed repeating | The first plan repeats. Traffic, queues and arrivals carry on. |
| Adaptive | A new plan is made from the current queues and the speeds of the cycle that just ended. Traffic carries on in the same way. |

In the repeating modes the card shows the cycle number, the time elapsed in this cycle and its planned length plus any hold. **Next phase** and **+1 s** continue into the next cycle. The arrival rates follow one clock from the start of the run. After 120 seconds the end rate continues, and the surge does not return.

The adaptive mode works lane by lane:

- **Queue.** As a cycle begins, each lane counts connected vehicles from the stop line back. Each must have moved at 5 km/h or less for at least two seconds, with gaps of up to 8 m. Counting stops at the first vehicle whose turn the phase does not serve or whose exit is blocked. If the queue reaches the edge of the simulated road, vehicles that have waited outside for at least two seconds are added and shown separately.
- **Speed.** Ideal simulated sensors sample every inbound lane once per second of the previous cycle, including holds. A cycle of 125.375 s therefore has 126 samples. Stationary vehicles count. Vehicles outside the simulated road do not.
- **Score.** D03 scores every lane that a phase serves. The phase score is 0.7 × its highest lane score + 0.3 × the mean of its lane scores. In the first cycle, or if any lane with a queue has no speed, all lanes use their queues only.

The phase table updates when a new cycle begins. The scoring card names the scoring mode. Scroll the sidebar to **Lane measurements** for the fallback reason, the measured cycle and each lane's queue, score, speed and sample coverage. This card stays available while Analytics Studio is open.

### Inspect a run

Open **Analytics** while an applied road is running, in any of the three modes. All values come from the simulated vehicles since the start of the run.

| View | What it shows |
|---|---|
| Overview | The planned greens, throughput, and the vehicles of each approach. Generated = outside + on road + completed. Queued = outside + slow, which is not the eligible queue that a plan is scored from. |
| Performance | Time spent outside, slow (5 km/h or less) and moving, without overlap. Standing still is part of slow. Travel time and delay of completed trips as mean, P50 and P95. |
| Algorithm | For a phase you choose: the queue, speed, weight and score of each lane, how they make the phase score, and how the allocator's rounds and bounds lead to its green. |
| Vehicles & sensors | Every unfinished vehicle, ten per page, including those outside. The speed samples of the current cycle in the repeating modes. |
| Events | The latest 200 events, newest first: cycles, queue-only fallbacks and clearance overruns. |

Delay is the travel time beyond what the same vehicle needs on the same path alone and without signals. Unfinished vehicles are left out of trip times, so a growing queue does not show up there. Means cover the whole run. P50 and P95 cover at most the latest 1,000 completed trips. The starting queue stands from the beginning, which does not count as a stop.

During playback the open view refreshes about twice per simulated second. It refreshes at once when you pause, step, restart or choose something. These numbers describe one simulated run and do not compare timing methods.

### Go back and look closer

Once traffic has been started, switch on **Workspace** in the playback card (Ctrl+3). Its tools take the place of the note and the timeline in both demos and in all three modes of an applied road.

| Tool | Effect |
|---|---|
| Time slider | Shows the whole run so far, over all cycles and holds. Drag it, or click anywhere on it. The traffic pauses, the chosen time is shown, and the run goes there when you let go. |
| Latest | Return to the furthest time reached. |
| Grid | Lines every 10 m, or 5 m when zoomed in, with a scale. |
| Slow | Dashed amber outlines for vehicles at 5 km/h or less, solid red ones for those standing still. |
| Bounds | The exact length, width and direction of each simulated vehicle. |
| Clean | Hide the status sidebar and all marks. |
| ‹ and › | Select the previous or next vehicle by ID, beginning with the one nearest to the junction. Clicking a vehicle selects it too, and clicking beside it selects none. |
| Follow | Keep the selected vehicle in the middle, also beyond the usual limits of the view. Zooming, panning or resetting the view ends it. Switching it off returns to the view from before. |

The selected vehicle is shown with its type, ID, approach and speed. **Play** from an earlier time repeats exactly what happened. **Restart**, another mode or another road starts a new history.

### Keyboard

| Keys | Action |
|---|---|
| Ctrl+1 | Open or close the Control Panel |
| Ctrl+2 | Open or close Analytics Studio |
| Ctrl+3 | Switch the workspace tools on or off, once traffic has been started |
| Left / Right, Page Up / Page Down, Home / End | Move the focused time slider by 1 s, by 10 s, or to the start or latest time |
| Esc | Deselect the vehicle while the intersection or a workspace tool has focus |
| + / −, arrow keys, 0 | Zoom, pan and reset while the intersection has focus |
| Tab / Shift+Tab | Move to the next or previous available control |
| Space | Activate the focused button |
| Left / Right | Choose another analytics view, explained phase or cycle mode while its button has focus |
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

Both the width and the height must reach a density's limit. Changing density changes sizes and spacing only: nothing is scaled, and panel states, running animations and keyboard focus are kept. Regular and Compact are designed to show everything without scrolling, except for lane measurements and the analytics views of applied roads. In Constrained, the panels and sidebar scroll when their content does not fit.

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

Traffic mode uses the Multiplicative Speed-Deficit Model. It has **not** been validated against field data. See the [M6 comparison](docs/M6-Handoff.md) for measurements in simulation.

    D = 1 - min(V, V_ref) / V_ref
    P = Q * (1 + alpha * D)

Q is the queue at the start of the cycle and V the average speed in km/h. Defaults are V_ref = 40 and alpha = 0.5 (`atlas.ScoringConfig`; alpha from 0 to 1, where 0 gives P = Q). They are separate from the timing settings. The CLI shows them but cannot edit them. Both settings are displayed without rounding (at least two decimals, for example `0.125` or `35.75`).

If any phase with a positive queue has no speed, or there is no previous cycle, **every** phase scores P = Q. An empty queue scores 0 and may lack a speed. Invalid readings (negative, NaN, infinite) are rejected, never treated as missing. The CLI treats typed speeds as previous-cycle measurements, so the first-cycle case is reachable only through `SpeedDeficitScorer`.

`SpeedDeficitScorer.Result.mode()` says which behavior applied, so that any interface can report it without repeating the rule: `QUEUE_ONLY_FALLBACK` if there is any fallback reason (even when alpha = 0), otherwise `CONFIGURED_QUEUE_ONLY` when alpha = 0, otherwise `SPEED_DEFICIT`. The CLI only words the mode.

`atlas.SpeedSummary` pools per-second samples (every vehicle, stationary ones included) into V and reports expected, valid, empty and dropped samples. The CLI takes one average per phase instead. `SpeedDeficitScorer` receives only the speed. The desktop app's adaptive mode reports the coverage beside each lane's score through `atlas.simulation.AdaptivePlan`. No coverage threshold has been chosen. `expectedSamples` rejects cycle lengths that are not whole seconds. The adaptive mode does not use it: it samples at 0, 1, 2 … seconds, before the realized end of the cycle.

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

The query covers one cycle and never wraps. `atlas.simulation` starts a new plan for each cycle in the repeating modes.

## Decisions

- **Demo clearance (O-01, approved 2026-12-31).** The T12 demo shows yellow for the first three seconds of each five-second clearance, followed by two seconds of all-red. This leaves the allocator and cycle length unchanged. For example, North shows green from 0 up to 42.5 s, yellow until 45.5 s, then all approaches show red until East starts at 47.5 s. These are demonstration settings only.

- **D07 (input format): accepted.** Interactive console prompts remain the primary input for measurements and explicit priority scores. The M6 evaluator reads JSON scenario files.
- **D03 (scoring model): accepted 2026-12-29 as experimental.** Implemented in M4. It replaces the original formula in the CLI.
- **M4 choices (2026-12-29):** typed speeds count as previous-cycle averages; sample aggregation and coverage are API only; scoring defaults are viewable, not editable; fractional cycles are rejected only by `expectedSamples`; speed is prompted even for empty queues.
- **M5.7 choices:** the adaptive mode scores lanes with the unchanged D03 defaults and combines them 0.7 / 0.3 per phase. The weights are design choices and have not been validated. [The M5.7 handoff](docs/M57-Handoff.md) lists the measurement rules.
- **M5.8 choices:** analytics only record. Neither scores nor signals depend on them. [The M5.8 handoff](docs/M58-Handoff.md) lists the definitions.
- **M5.9 choices:** going back simulates the run again from its start instead of storing snapshots. [The M5.9 handoff](docs/M59-Handoff.md) explains replays and following.

## Architecture

| Package | Role | May depend on |
|---|---|---|
| `atlas` | Scoring, allocation, cycle plan and cycle state | nothing else in the project |
| `atlas.cli` | Console interface | `atlas` |
| `atlas.road` | Intersection geometry in metres, with east and south positive | nothing else in the project |
| `atlas.simulation` | Demos, scenario validation, vehicle mixes, seeded demand, signals, playback, motion, lane measurements, adaptive plans and run analytics | `atlas`, `atlas.road`, `atlas.baseline` for evaluation only |
| `atlas.evaluation` | Headless experiment runner, matched comparisons and CSV exports | `atlas.simulation`, `atlas.road`, Gson |
| `atlas.ui` and `atlas.ui.viewport` | Dashboard, playback clock, camera, Canvas painters and navigation | `atlas`, `atlas.road`, `atlas.simulation` |
| `atlas.baseline` | Historical formula, for comparison only | `atlas` |

The `atlas` package holds scoring (`ScoringConfig`, `TrafficObservation`, `SpeedSummary`, `SpeedDeficitScorer`, `ScoringMode`), allocation and results (`CyclePlan`, `PhaseInterval`, `CycleState`, `SignalState`), with no console dependency, for reuse by other interfaces. The `atlas.cli` package (`AtlasCLI`, `InputHandler`, `ResultFormatter`) handles the console and depends on `atlas`, never the reverse. The `atlas.baseline` package (`Phase`, `TrafficLightAlgorithm`) holds the historical formula for comparison; it depends on `atlas`, and neither `atlas` nor `atlas.cli` uses it.

Only `atlas.ui` and its subpackages may use JavaFX. Architecture tests guard this boundary. The viewport uses a shared camera for all layers. At 1× the shorter axis spans 60 metres.

Both demos advance traffic in 1/64-second steps and interpolate positions between steps. T12 checks whether a car can enter on green and clear before the next green. Advanced traffic checks movement compatibility and reserves room in the receiving lane. A lane change needs gaps ahead and behind. Drivers who cannot move over in time continue straight.

| In `atlas.ui` | Responsibility |
|---|---|
| `AtlasApp` | Starts the app: loads the fonts and dashboard, then sizes and shows the window |
| `DashboardController` | Connects the panel buttons, shortcuts, focus and density |
| `ControlPanelController`, `StatusSidebarController` | Control Panel's Hide button; sidebar cards |
| `PlaybackBarController`, `TrafficDemo` | Playback buttons, cycle modes and timeline; the traffic that is running and its replays |
| `WorkspaceToolsController` | Time slider, marks, selecting and following vehicles |
| `MeasuredInputs` | Lane measurements behind an adaptive plan |
| `AnalyticsController`, `AnalyticsText` | The five analytics views of applied roads; their wording, without JavaFX classes |
| `AnalyticsTable`, `Pager` | Tables that keep their labels; paging through long lists |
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

On Windows, run `.\scripts\verify-atlas.cmd` for default verification and `.\scripts\verify-atlas.cmd "-Datlas.ui.tests=true"` for the full suite. Each invocation copies the current sources and POM into a fresh temporary directory and prints its location. The build log and generated screenshots stay there for inspection. Add `"-Dtest=NavigationUiTest"` to the graphical command for a focused run. JUnit counts a skipped parameterized test once and counts every case when it runs.

GitHub Actions runs `mvn clean verify` on Ubuntu with Java 21 for pushes and pull requests to `main`. It has no graphical tests, so run those locally after changing the desktop app.

### Desktop app coverage

Geometry and camera tests check alignment and navigation limits. Pixel tests cover road markings, scenery, signal placement and resize behavior. Navigation tests exercise the keyboard and mouse in the dashboard.

Simulation tests check phase boundaries, replay at different speeds, queue discharge, braking, following distance and entry on green. Playback UI tests exercise the controls, timeline, signal lamps, cars, window visibility and camera retention. Multi-cycle tests check that traffic carries over, that runs repeat at any speed or frame rate, and the queue, sampling and fallback rules. The cycle mode UI tests save screenshots at three window sizes with each combination of panels. Analytics tests recount a run from its vehicles. The Analytics Studio tests compare each view with that record, and check its refresh, keyboard access and fit at the same three sizes. Replay tests compare earlier times with runs that never went back. The workspace tests cover cancelled and failed replays, marks, following and fit.

- **No display needed:** package boundaries, panel state, density limits, window sizing, FXML files and their controllers, style classes, bundled fonts, and a check that no view contains an invented number.
- **Graphical:** layout at 18 window sizes in all four panel states, the approved 1440×900 geometry, cut-off text, the system-font fallback, animation and reversal, resizing across densities during an animation, shortcuts, Tab order, focus and startup focus.

### Domain, CLI and historical coverage

The legacy test package preserves the M1 calculation and its test-only Phase. The two baseline tests expect 145 and 122.5 seconds. The production allocator must return 120 seconds for the same two scenarios. Historical-formula tests keep the original scores, greens and timeline. D03 tests follow specifications T12-T14 and T19-T34. T34 is covered in two places: `SpeedSummaryTest` checks the sample count, and `ContinuousRunTest` checks a 90-second window followed by a 120-second one, windows with fractional holds, and that Q is read as each cycle begins. The remaining tests cover invalid data, a real Phase integration case, score extremes, both bounds, and 20,000 seeded property scenarios. CLI tests cover both input modes, non-zero speeds, field-level recovery, cancellation, six phases, repeated runs and end of input. Input tests check that the phase-count message follows the timing configuration. Timeline tests cover continuity, custom clearance, zero-length intervals and immutability. Formatter tests also run under a comma-decimal locale. Scoring-mode tests cover each mode, the fallback precedence and the rejection of inconsistent results. Cycle-state tests cover every green and clearance boundary of T12 and the neighboring doubles, the exclusive cycle end, invalid times, custom clearance, zero-length and inexact intervals, malformed plans and 2,000 seeded plans. All generated build files belong in target/.

## Known limitations

**Research**

- D03 is experimental. The [M6 experiment](docs/M6-Handoff.md) uses synthetic traffic at one intersection. A real-world waiting-time benefit remains unproven.
- T12 and the advanced demo each cover one cycle of simulated passenger traffic. Applied roads in the desktop app use ideal simulated sensors. Only the evaluator simulates lost speed samples. There is no live traffic input.
- Analytics Studio describes one simulated run at a time. It does not compare runs or export its values.

**Desktop app**

- Scenario settings last for the current session. Vehicle dimensions, driver parameters and demand presets are illustrative. Use the CLI to enter measured speeds or explicit priority scores.
- Launching the desktop app has been verified on Windows 11 with both Oracle JDK 24.0.2 and Eclipse Temurin JDK 21.0.13.1. Running it graphically on macOS or Linux is not yet verified, and the CI workflow does not open the window.
- On JDK 24, JavaFX 21 prints warnings about native access and `sun.misc.Unsafe` at startup. They do not stop the app and are deliberately not hidden.
- Content areas shorter than about 452 pixels are best effort: with Analytics Studio open, the viewport drops below its intended minimum height of 180. This mainly affects small screens at 150% scaling or more.
- The minimum window size is set from the primary screen at launch and is not updated if the window moves to a smaller screen.
- The first resize across a density limit after launch can pause briefly.
- In the repeating modes one frame makes up for at most 0.25 s of real time. After the computer sleeps, playback continues from where it was.
- Going to another time simulates the run again from its start, so it takes longer the further that time is from the start. The window stays usable meanwhile.
- While the workspace is off, its switch cannot be reached with Tab. Use Ctrl+3.
- If more vehicles arrive than can leave, the queue outside the simulated road keeps growing for as long as a repeating mode runs.
