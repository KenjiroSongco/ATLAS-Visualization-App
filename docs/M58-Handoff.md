# M5.8 Analytics Studio handoff

The working branch is `feature/m5-8-analytics`, based on the M5.7 merge at `8d64415`. See [M5.7](M57-Handoff.md) for the cycle modes and measurement rules. Kenjiro handles Git publication.

## Reproduce the demonstration

1. Run `mvn javafx:run`. Open **Road layouts** and select **Major intersection**. In **Vehicles**, select **All types with buses**. Keep seed 56 and the other demand settings.
2. Select **Apply changes**, then **Run applied road**. Select **Adaptive**, then open **Analytics** (Ctrl+2).
3. Select **Algorithm**. Cycle 1 is a queue-only fallback because no cycle has been measured yet.
4. Select **Next phase** four times. Cycle 2 is scored by D03. Choose each phase to follow its lanes to the phase score and the allocation rounds to its green.
5. Select **Next phase** four more times. At the start of cycle 3 (245.375 s), **Overview** should show 168 generated, 0 outside, 46 on the road and 122 completed. **Performance** should show a median completed travel time of 55.5 s and P95 of 116.4 s.
6. Select **Vehicles & sensors** and use **Next** to page through the 46 unfinished vehicles. Select **Events** to find the first-cycle fallback and the cycle 2 **EW thru** clearance overrun. The hold began at 220 s and lasted 5.375 s (displayed as 5.38 s).
7. Select **Overview**, then **Play**. The values follow about twice per simulated second. **Pause**, **+1 s** and **Restart** update them at once.
8. Switch on **Advanced demo**. Analytics Studio returns to its empty cards, as in T12.

## Definitions

- **Generated** counts arrivals processed by the simulation, including the starting queue. It always equals outside + on road + completed. Waiting starts at the scheduled arrival time. Even with a clear road, waiting until the next simulation step can add up to 1/64 s.
- **Queued** is outside + slow, where slow means 5 km/h or less on the simulated road. It is not the eligible queue of a phase, which the Algorithm view shows.
- **Times** start at the arrival, or at zero for the starting queue. Outside, slow and moving never overlap. Stopped is the part of slow at a speed of exactly 0. Outside and slow are shown separately and are never added up.
- **Stops** count each time a vehicle comes to a stand on the road. Standing in the starting queue is not a stop.
- **Delay** is the travel time of a completed trip beyond the time the same vehicle needs from the same place on the same path, alone and without signals.
- **Samples.** Means cover all completed trips. P50 and P95 use the nearest rank among at most the latest 1,000. Unfinished vehicles are not in any trip time.
- **Throughput** is completed vehicles per hour since the start of the run.

## Implementation and decisions

- **Recording.** `TrafficLedger` and `EventLog` in `atlas.simulation` record each 1/64 s step. `DemoPlayback` exposes immutable `TrafficAnalytics`, `UnfinishedPage`, `RunEvent` and `PlanExplanation` values. Nothing feeds back into the simulation. Between two steps the values are those of the last whole step.
- **Explanation.** `Allocator.trace` reruns the existing allocator with the plan's scores and timing settings to record each round. The UI only formats the results.
- **Loading.** `analytics-views.fxml` is loaded when an applied road first runs and then takes the place of the empty cards inside the same drawer. The startup screen, T12 and the advanced demo keep their cards and controls.
- **Refreshing.** Only the view on screen is filled in, and nothing is asked for while the panel is closed. Labels are kept and only their text changes, so the scroll position, page and chosen phase stay. A restart or another mode goes back to the first page.
- **Layout.** Each view has two cards side by side, which are stacked in a narrow drawer. The view scrolls below a fixed row of buttons.

The measurement inputs in the Control Panel remain inactive. Fixed and adaptive timing have not been compared, and no waiting-time benefit is claimed.

## Local verification

Windows 11, Eclipse Temurin 21.0.13.1 and Maven 3.10.3 on 1 January 2027. The verification script used separate temporary copies.

- Default verification passed 917 tests with 190 graphical checks skipped.
- Graphical verification passed all 1,160 tests with no skips, up from 1,093 on M5.7. The verification script confirmed the source and POM matched the tested copy.
- Of 191 M5.7 screenshots, 179 matched byte for byte. All 12 differences were confined to the open Analytics drawer during adaptive playback. The new views have 66 additional screenshots. CI and other operating systems remain unverified for M5.8.
- Independent probes compared traffic with M5.7 at 480 checkpoints across all five road presets and all three modes. Motion, plans, demand accounting, wait times and stops matched. The allocator matched the M5.7 checksum on 40,000 cases. Traces agreed with final greens across 76,210 rounds.
- A 2,600 s adaptive run matched at 1× and 4×. Of 1,521 vehicles generated, 1,492 completed and 29 remained on the road. Nearest-rank checks covered both the initial sample and the rolling 1,000-trip limit. The traffic and T12 CLI examples matched M5.7.
- The live resize check covered all five views with both panels open, from about 1010×490 to 1440×900 and 1536×793 at 125%. The smallest viewport retained 180 px height. At 1536×793 with both panels open, back-to-back median JavaFX pulse intervals were 32.05 ms on M5.7 and 32.13 ms on M5.8. An earlier M5.7 run measured 6.85 ms. These short 140-interval samples varied with testing conditions and preceded the final paging and formatting fixes. They do not establish sustained frame rates.

The graphical tests save screenshots to `target/ui-screenshots/m58-analytics/` at 1440×900, 1536×793 and 1010×490, for each view with Analytics alone and with both panels. Views that scroll have a second image ending in `-end`. A clean build removes them.
