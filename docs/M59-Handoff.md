# M5.9 Advanced Workspace handoff

The working branch is `feature/m5-9-workspace`, based on the M5.8 merge at `61f5acb`. See [M5.8](M58-Handoff.md) for the analytics definitions.

## Reproduce the demonstration

1. Run `mvn javafx:run`. In **Road layouts**, select **Major intersection**. In **Vehicles**, select **All types with buses**. Keep seed 56. Select **Apply changes**, **Run applied road**, then **Adaptive**.
2. Switch on **Workspace** in the playback card (Ctrl+3) and **Analytics** (Ctrl+2). Select **Next phase** eight times. Cycle 3 begins at 245.375 s with 168 generated and 122 completed trips.
3. Drag the slider back to about 222 s in cycle 2. The label previews the time. Release to replay the all-red hold that started at 220 s. At 222.25 s Analytics shows 152 generated and 107 completed trips.
4. Select **Latest** to return to cycle 3. With the slider focused, Left goes back 1 s, Page Down goes back 10 s and Home goes to the start.
5. Switch on **Grid**, **Slow** and **Bounds**. Click a vehicle, then select **Follow** and **Play**. Drag the road to end following.
6. Select **Clean** to hide the sidebar and the marks. Switch off **Workspace** to return to the usual card.

## Behaviour

- **History.** The slider covers the time since the start of the run, including holds and all earlier cycles. Going back keeps the latest time. Restart, another mode and another road begin a new history.
- **Replay.** `DemoPlayback.prepareReplay` starts a fresh run with the same seed. `TrafficDemo` advances it on one daemon thread, in steps of a simulated second between which it can be cancelled. Only the JavaFX thread commits it, and only if it is still the last request. Until then, the former traffic stays on screen.
- **Cancelling.** Another time, Play, +1 s, Next phase, Restart, another mode or road, the road editor, hiding the window and switching the workspace off all cancel a replay. Changing the speed does not. A failure is logged and reported beside the slider, and the traffic stays as it was.
- **Marks.** Grid, Slow and Bounds are drawn over the same canvas. Without any mark or selection, the viewport has no overlay. Slow uses the 5 km/h limit of queues and analytics through `Vehicle.slow`.
- **Selecting.** A click counts within the vehicle's turned rectangle, or up to 6 pixels beside it. The selection is an ID. It is kept when going back if the vehicle is on the road then.
- **Following.** `ViewportPane.track` replaces the camera for a while and leaves the chosen view alone, so a vehicle stays in the middle beyond the pan limits. Zooming, panning or resetting continues from there within the usual limits. Following also ends when the vehicle leaves or is deselected, and with a new start, the editor or the workspace.
- **Layout.** `workspace-tools.fxml` is loaded when the workspace is first switched on. The playback card keeps its height, and its buttons, clock and switch keep their places.

These tools only look at the simulation. Physics, scoring, timing and demand are unchanged, and no waiting-time benefit is claimed.

## Tests

- `ReplayTest` (no display): replays against runs that never went back, in all five kinds of playback, and cancelled or stale requests.
- `VehicleBoxTest` (no display): hits on turned vehicles, the 5 km/h limit, grid and scale.
- `WorkspaceUiTest` (graphical): the slider with mouse and keyboard, both ends of the history, cancelled and failed replays, marks, clean view, selecting, following, Tab order and fit.

**M5.9-A01** checks that overlays and vehicle following affect only the display. **M5.9-A02** checks replay at matching timestamps, including the random generators and signal controller.

## Local verification

Windows, Temurin 21.0.13.1 and Maven 3.10.3, 1 January 2027.

- Default clean verification passed 950 tests and skipped 209 graphical checks. Graphical clean verification passed all 1,240 tests, up from 1,160 on M5.8. The verification script matched the source and POM to each tested copy. Both CLI examples matched M5.8.
- All 257 M5.8 screenshots were compared. Forty matched byte for byte. In the other 217 the changes were confined to the playback header with the new Workspace switch. There are 24 new workspace screenshots.
- Switching each overlay on and off restored identical pixels. Resizing through Clean introduced a one-level rounding difference in 167 of 240,588 pixels in a 1010×490 check. The resize assertion permits a difference of one per colour channel.
- Independent replay checks matched 1,050 states across all five road presets and three applied-road modes. They compared the four random generators, pending arrivals, signal state, plans, vehicles, sensor coverage, analytics and events, including continued playback after a seek.
- In a mixed-fleet adaptive run, reconstructing 600 s took about 0.20 s and 1,800 s about 0.59 s after warm-up. The cost grows with the target time. The history belongs to the current run and is held in memory.
- A JavaFX probe checked the cycle 2 hold and return to cycle 3 at 1010×490, 1250×710, 1440×900 and 1536×793. Playback displays hundredths rounded down while Analytics rounds measurements to the nearest hundredth. At 245.375 s they display 245.37 and 245.38 respectively.
- At 1536×793 and 125% display scaling with both panels open, median JavaFX pulse intervals were 7.20 ms with Workspace closed and 7.93 ms with Grid, Slow, Bounds and Follow on. These short 140-interval samples preceded the final review fixes and vary with system load.

`WorkspaceUiTest` saves screenshots to `target/ui-screenshots/m59-workspace/` at 1440×900, 1536×793 and 1010×490, for each combination of panels with marks and, ending in `-follow`, while following. A clean build removes them.
