# M5.10 Stabilization and M6 handoff

1 January 2027 · Windows 11 · Temurin 21.0.13.1 · Maven 3.10.3

The candidate includes [M5.9 Advanced Workspace](M59-Handoff.md) and one stabilization fix. At review, the local branch was `feature/m5-9-workspace` and GitHub `main` was at the M5.8 merge `61f5acb`. M5.9 and M5.10 await publication and CI.

## A01 · Regression

Both clean builds passed and the verification script matched the tested source and POM to the checkout. Default verification passed 950 tests with 210 graphical checks skipped. Graphical verification passed all **1,241 tests** with zero failures, errors or skips, including 48 workspace checks. The new replay regression accounts for the increase from 1,240 in M5.9.

Run these commands from the repository root with JDK 21. The script builds a temporary copy, then checks its source and POM against the checkout. Run the second command in a desktop session.

```powershell
.\scripts\verify-atlas.cmd
.\scripts\verify-atlas.cmd "-Datlas.ui.tests=true"
```

## A02 · Playback and visual checks

All 281 screenshots from the final suite matched the M5.9 images byte for byte. The live and six-phase checks added 14 local captures under `target/ui-screenshots/m510-stabilization/`. See `resize1024.png`, `hold.png`, `latest.png` and `restored.png`. A clean build in the checkout removes these local captures.

- **T12 and CLI.** Both CLI examples matched M5.9. T12 allocated 42.5, 17, 25.5 and 15 seconds of green over 120 seconds. In the desktop app, +1 s and Next phase reached 1.00 and 47.50 seconds. Hiding and reopening the window left playback paused.
- **Adaptive replay.** Follow the [seed 56 demo](M59-Handoff.md#reproduce-the-demonstration). At 222.25 s, the all-red hold was active with 152 generated and 107 completed. Latest returned to cycle 3 at 245.375 s with 168 generated and 122 completed.
- **Backlog and a corrected label.** On Standard Urban, choose six custom phases, putting East left and South left in phases 5 and 6. Set each initial queue to 60. In Adaptive, follow vehicle 0 from the start. At 373 s, 443 generated vehicles comprised 141 outside, 168 on the road and 134 completed. Seeking back to 1.25 s restored vehicle 0 but used to leave a message saying it was absent. The message now expires when simulation time changes. The repeated check confirmed the neutral inspection prompt, tracking off, and identical vehicles and analytics on return to 373 s. A T12 regression also covers this case in `WorkspaceUiTest`.
- **Long run.** For the mixed-fleet demo, analytics, events and plan explanations agreed each simulated second at 1× and 4× through 2,600 s. Cycle 22 had 1,521 generated, 1,492 completed, 29 on the road and zero outside. Travel and delay percentiles matched independent nearest-rank calculations at 22 checkpoints.
- **Resizing.** With both panels, Grid, Slow, Bounds and Follow active at 125% scaling, content sizes of 1010×490, 1266×682, 1440×900 and 1536×793 retained road views of 466×180, 674×308, 712×376 and 944×417. The playback controls stayed inside the card. Small panels scroll vertically.

## A03 · Performance observations

The final JavaFX build ran Major intersection, All types with buses, seed 56, Adaptive, at 1536×793 and 125% scaling. Each row uses 240 successive AnimationTimer intervals after 60 warm-up pulses. These short samples measure pulse timing and include system load. The roadmap sets no timing threshold.

| Panels and workspace | Speed | Median (ms) | P95 (ms) | Maximum (ms) |
| --- | ---: | ---: | ---: | ---: |
| Both closed | 1× | 7.17 | 11.11 | 14.29 |
| Controls | 1× | 6.89 | 10.56 | 17.43 |
| Analytics | 1× | 7.00 | 10.52 | 16.38 |
| Both open | 1× | 6.91 | 10.48 | 11.96 |
| Both open, Grid, Slow, Bounds and Follow | 1× | 7.92 | 11.55 | 16.59 |
| Same tools | 4× | 7.42 | 10.11 | 26.16 |

Reconstruction from seed took 16, 73, 194 and 579 ms for 60, 245, 600 and 1,800 simulated seconds after warm-up. The last seek reproduced the original vehicles, events and analytics. These timings exclude drawing.

## A04 · Release limits and M6 decisions

- Replay cost grows with elapsed time. Sustained excess arrivals grow the external queue. During playback the departure message can last one frame. At a pause it stays until time changes. The Workspace clock truncates hundredths while Analytics rounds to the nearest hundredth.
- Graphical evidence covers Windows. Content heights below about 452 px can reduce the road view below 180 px. The desktop measurement inputs are inactive. Scenario settings and replay history are session-local.
- **Baseline.** Fixed repeating reuses the initial queue allocation. M6 needs a separate four-phase baseline with 25 s green per phase. Define and save matched arrivals, routes, vehicles, initial queues, service assumptions, observation cutoff and deadline. Repeating runs currently continue arrivals at the end rate.
- **Measurement.** Agree on the denominator and handling of incomplete trips before comparing controllers. The proposed wait combines disjoint external and in-road low-speed intervals. Stopped time is already included in low-speed time. The [M5.8 definitions](M58-Handoff.md#definitions) distinguish full-run means from percentiles over the latest 1,000 completions.
- **Evaluation gates.** E01 must give means of 50 s and 40 s for the two-vehicle example, no mean for an empty sample and no percentage for a zero baseline. For E02 stop arrivals at the cutoff and drain until completion or the shared deadline. If either controller has outstanding demand at the deadline, report both queues and omit percentage reduction.
- **Research scope.** M6 covers JSON scenarios, matched comparisons, sensor error, D03 sensitivity and research exports. Current sensors are ideal and vehicle parameters are illustrative. D03 remains experimental. The 20% waiting-time reduction is an unverified hypothesis.
