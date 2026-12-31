# M5.6 customization handoff

The working branch is `feature/m5-6-customization`, based on the M5.5 merge at `e4d5741`. See [M5.5](M55-Handoff.md) for the original advanced demo. Kenjiro handles Git publication.

## Reproduce the demonstration

Run `mvn javafx:run`. Open **Road layouts** and select **Major intersection**. In **Vehicles**, select **All types with buses**. In **Demand**, keep seed 56 and the default starting queues of 8, 5, 8 and 5 from north clockwise. Select **Apply changes** and **Run applied road**. Pause and use **Next phase** to inspect protected left turns. **Restart** repeats the traffic. Reopen **Road layouts** to edit the scenario or return to T12.

To check recovery, choose **Standard urban** with the same fleet. The editor should explain the bus clearance problem. Increase the corner radius to 7.5 m or restore Major intersection. A total other than 100% prevents application. Reselect a preset to replace invalid text for that section.

## Implementation and decisions

- **M5.6-A01** covers five presets and independent arm edits. Each arm has 1–4 inbound and 1–4 outbound lanes. Lane width and corner radius apply to the junction. Changing inbound count restores the arm's usual connections. Removing a target lane can invalidate connections from other arms, which the editor lists for repair.
- **M5.6-A02** covers invalid connections, phase conflicts and vehicle totals. The editor supports 2–6 phases and checks movement coverage, timing feasibility and vehicle fit. It keeps the draft separate from the last applied configuration. Vehicle dimensions, speeds, clearances and fleet shares are illustrative design choices.
- **M5.6-A03** covers deterministic demand. Each approach has an independent random sequence. Starting queues range from 0 to 60 per arm. Base rates range from 0 to 3,600 vehicles per hour. One shared surge adds up to 300%. The seed ranges from 0 to 999,999. Default turn shares follow permitted movements. Explicit shares must total 100% and use permitted turns.
- The custom run uses the eligible part of the entire starting queue, including vehicles waiting outside the simulated road, for O-03. O-07 keeps extra all-red separate from the 120-second plan. The vehicle schedule extends to 300 seconds to allow for holds.
- Custom vehicles enter the correct lane for their route. Lane changes remain in Advanced demo. Configurations last for one session. The measurement panel and analytics remain inactive. Adaptive cycles and live sampling are outside this milestone. No field calibration or waiting-time benefit is claimed.

## Local verification

Windows 11, Temurin 21.0.13.1 and Maven 3.10.3, using the repository verification script in separate temporary copies on 1 January 2027.

- `mvn clean verify` passed with 826 tests run and 166 skipped.
- `mvn clean verify "-Datlas.ui.tests=true"` passed all 1,039 tests. Parameterized graphical tests count separately when enabled.
- The CLI four-phase output matched M5.5. All 84 launch-layout screenshots matched below the changed toolbar. The six-phase table was checked at 1010×490 after widening its name column.

Independent probes checked 320 lane-count edits, 15 preset and phase-scheme combinations and 640 approach-isolation cases. Repeated demand schedules matched across 33,260 trips. A separate 30-run simulation check covered all five presets, all 11 vehicle types and heavy demand. It sampled 232,142 simulation steps, 1,872 stop-line entries and 7,250 playback comparisons between 1× and 4×. No sampled overlaps, curb incursions, abrupt jumps or mismatches were found.

The desktop check used 125% scaling, 1536×793 maximized content and 1010×491 restored content. It exercised all four panel states, the editor, phase skips, completion, replay and returning to T12. Local screenshots are in `target/ui-screenshots/m56-customization/`. A clean build inside the checkout removes them. CI and non-Windows graphical runs remain unverified.
