# M5.5 advanced intersection handoff

Built on `0851dc2` on `feature/m5-5-advanced-intersection`. The [MVP handoff](MVP-Handoff.md) records the earlier T12 baseline. Kenjiro owns Git publication.

## Walkthrough

Run `mvn javafx:run`. **Play** still starts T12. Select **Advanced demo** for a paused Standard Urban intersection with two inbound and two outbound lanes per arm. Press **Play** and watch the east and west cars move across lanes around seconds 2–6. At second 47 the slow car is still clearing. **Next phase** reaches protected left turns. Step five seconds to see the cars turning. Continue through the east/west groups to completion. Switch off the demo for T12.

Seed 55 produces the following plan from the initial eligible queues (O-03).

| Movement group | Score | Planned green (s) |
| --- | ---: | ---: |
| North/south through and right | 7 | 40.8333 |
| North/south left | 1 | 15 |
| East/west through and right | 5 | 29.1667 |
| East/west left | 2 | 15 |

O-07 keeps 100 seconds of green and 20 of clearance in the plan. The simulation samples transitions at 64 Hz. The first clearance ends on tick time 45.84375 s, within one tick of the planned boundary. A further 142 ticks on all-red delay the next green to 48.0625 s. The cycle finishes at 122.21875 s. The completed display rounds both times to 122.22 s.

## Verification

Windows 11, Temurin 21.0.13.1 and Maven 3.10.3. The Windows verification script ran clean builds in temporary copies.

- `mvn clean verify` passed with 604 run and 134 skipped.
- `mvn clean verify "-Datlas.ui.tests=true"` passed all 766 tests with none skipped. Parameterized graphical cases count separately when enabled.

- The four-phase CLI example matched the M5.4 baseline and retained a 120-second cycle.
- Independent vehicle rectangle and curb checks sampled 187,850 steps over seeds 1–23 and 55. All 24 runs completed. All 895 observed stop-line entries occurred on green. No overlaps, curb intrusions or discontinuities were detected. Seed 55 matched at 245 half-second samples at 1× and 4×.
- A separate JavaFX run at 125% scaling covered all panel states, 1536×793 and 1010×491 content, restart, stepping, phase skips, speed, replay and the return to T12. The local captures and logs in `target/ui-screenshots/m55-advanced/` are untracked build evidence. A clean build in the repository deletes them.
- A01 covers blocked exits and discharge after reopening. A02 checks lane sharing, turns and gaps. A03 exercises simultaneous compatible movements. A04 verifies extended clearance and preserved green allocations.

## Limits

The seed deliberately includes approaching cars in the wrong lane and a slow arrival. Only a driver needing a different lane to turn attempts a lane change, one per arm at a time. A driver who misses the gap continues straight. Exit blockage is test-only. A phase skip stops after about 60 simulated seconds of continuous hold without releasing a conflicting green. The simulation covers one cycle. It provides no field validation or measured waiting-time benefit. CI and non-Windows graphical runs remain unverified.
