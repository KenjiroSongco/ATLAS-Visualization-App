# ATLAS MVP handoff

31 December 2026 · M5.2 closeout and approved M5.3–M5.4 batch

The working tree builds on `34b20c5` on `feature/m5-2-static-intersection`.
Check Git for subsequent publication. Kenjiro owns commits, pushes and merges.
The older vault planning status predates these changes.

## Reproduce the demo

1. Run `mvn javafx:run` with Java 21. Press Play to switch from Standard Urban to the one-lane T12 demo. Watch a queue discharge while the other approaches wait.
2. Pause and restart. Use +1 s to reach 43 s for North yellow and 46 s for all-red. Next phase reaches East green at 47.5 s.
3. Try both panels, zoom and drag. Double-click resets the camera. Restart resets time. At 4× the 120-second cycle takes about 30 seconds. At the end, verify all-red and use Play again.

## Scope and evidence

- M5.2 closed with 501 tests including navigation through all four panel states at fitted and 4× views. Rapid scripted resizing also caused long pauses in an empty JavaFX stage. The underlying cause remains open. No renderer quality was removed.
- Kenjiro approved O-01 for this demo only. Three seconds of yellow and two seconds of all-red use the existing clearance. T12 green starts are 0, 47.5, 69.5 and 100 seconds. The demo stops at 120 without querying the exclusive endpoint.
- The built-in seed is 12. T12 scores shape the illustrative demand. The moving cars do not supply inputs to D03. This demonstration cannot validate the waiting-time hypothesis.
- Windows 11, Temurin 21.0.13.1, 125% display scaling. Default Maven verification passed 466 tests and skipped 125. Graphical verification passed all 616. The CLI demo output matched M5.2. Launch screenshots matched above the playback area in all 84 comparisons.
- An independent temporary check ran seeds 0–49 at 64 steps per second. All 2,337 stop-line entries occurred on green. No vehicle overlap or simultaneous occupancy by different approaches was observed. Vehicle and signal state matched at 12,050 sample times across 1× and 4×.
- Run the two verification commands in [README](../README.md#testing) after changes. Tests in `atlas.simulation` cover the domain. `PlaybackUiTest` covers controls, lamps, timing, layout and camera continuity.

## Next review

Confirm the demonstration visually before publishing. Scenario editing, adaptive cycles, turns, lane changes, live analytics and measured evaluation remain outside this MVP. At extreme viewport widths the ends of the simulated approaches at 150 m can become visible. Confirm the next milestone with Kenjiro before expanding scope.
