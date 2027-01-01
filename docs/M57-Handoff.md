# M5.7 adaptive cycles handoff

The working branch is `feature/m5-7-adaptive-cycles`, based on the M5.6 merge at `060622d`. See [M5.6](M56-Handoff.md) for the road editor and seeded demand. Kenjiro handles Git publication.

## Reproduce the demonstration

1. Run `mvn javafx:run`. Open **Road layouts** and select **Major intersection**. In **Vehicles**, select **All types with buses**. Keep seed 56 and the other demand settings.
2. Select **Apply changes**, then **Run applied road**. In the playback card select **Adaptive**. The run returns to zero and pauses.
3. Cycle 1 has greens of about 41.6, 15.0, 19.9 and 23.4 s. The scoring card shows **Queue-only fallback** because no cycle has been measured yet.
4. Select **Next phase** four times. Cycle 2 begins with greens of 55, 15, 15 and 15 s. Scroll the sidebar to **Lane measurements**. Cycle 1 took 120 s and had 120 samples due per lane and phase.
5. Select **Next phase** four more times. Cycle 3 begins with greens of about 38.0, 19.6, 27.4 and 15.0 s. Cycle 2 took 125.375 s including holds, displayed as 125.38 s, and had 126 samples due per lane and phase.
6. **Restart** repeats cycle 1. Select **Fixed repeating** to see the same starting traffic with a plan that does not change. **Single cycle** stops at the end as in M5.6.

Use the four-phase example to demonstrate reallocation. With six phases at default timing, six 15 s minimum greens and six 5 s clearances consume all 120 s. Scores can change while every green stays at 15 s.

## Implementation and decisions

- **Modes.** `RoadScenario.playback(CycleMode)` offers single, fixed and adaptive playback. T12 and the advanced demo keep their single cycle. The chosen mode stays selected for other applied roads in the session.
- **Continuity.** `ContinuousRun` starts the next cycle in the simulation step that ends the last clearance, including any O-07 hold. Traffic, outside queues and the arrival clock carry on. Arrivals begin with the same vehicles as in M5.6 and are drawn as needed after that. The end rate continues after 120 s, and the surge happens once.
- **Queues.** They are read as a cycle begins, before anything moves. A vehicle needs two seconds at 5 km/h or less. Gaps may be up to 8 m, also between the stop line and the first vehicle. Each vehicle's exit is checked on its own. Vehicles outside the road count as known backlog after two seconds, only if the queue reaches them. The starting queue counts at once. The note's **waiting outside** total includes everyone outside.
- **Speeds.** Ideal sensors cover up to 200 m before the stop line, which is more than the simulated road has now. They sample at whole seconds before the realized end of the cycle. Coverage is shown without a threshold.
- **Scores.** D03 and its defaults are unchanged. It scores all lanes at once, so the first cycle or one missing speed on a lane with a queue makes every lane use its queue only. A phase scores 0.7 × its highest lane + 0.3 × the mean. These weights are experimental and are kept in `AdaptivePlan`.
- **Display.** The table and lane measurements change once per cycle. A frame makes up for at most 0.25 s of real time in the repeating modes, so waking from sleep does not freeze the window. **+1 s**, **Next phase** and the simulation steps are not limited.

Analytics Studio and the measurement inputs remain inactive. Fixed and adaptive timing have not been compared, and no waiting-time benefit is claimed.

## Local verification

Windows 11, Eclipse Temurin 21.0.13.1 and Maven 3.10.3 on 1 January 2027. The repository verification script built separate temporary copies.

- Default verification passed 866 tests and skipped 176 graphical checks before the final change to create mode buttons only for applied roads.
- Final `mvn clean verify "-Datlas.ui.tests=true"` passed all 1,093 tests with no failures, errors or skips. This includes M5.7-A01 through A04 and T34. The verification script confirmed the tested sources and POM matched the checkout.
- Of the 161 M5.6 graphical references, 153 matched byte for byte. In the eight applied-road images, only the playback button row changed. All 30 new cycle screenshots matched across the final controller correction. CI and non-Windows graphical execution remain unverified.

Independent checks compared 730 simulated seconds at 1× and 4× in both repeating modes on all five presets. All 7,300 comparisons matched across 60 cycle transitions. The first 300 seconds of seeded demand matched the M5.6 checksum across 239,775 trips. The CLI traffic and T12 examples also matched M5.6.

The live JavaFX check used 1536×793 at 125% scaling. At the start of the mixed-fleet Major intersection run, the median adaptive pulse interval was 8.45 ms with both panels closed and 7.22 ms with both open. M5.6 measured 7.41 and 6.87 ms respectively. These short samples of 140 intervals per state preceded the startup button fix. They do not establish sustained frame rates. Resizing with both panels open kept the same paused cycle and a 180 px high viewport at about 1010×490. A separate six-phase run with 60 starting vehicles per approach showed no clipped labels at that size over four sampled cycles.

The cycle mode tests save screenshots to `target/ui-screenshots/m57-cycles/` at 1440×900, 1536×793 and 1010×490. A clean build removes them.
