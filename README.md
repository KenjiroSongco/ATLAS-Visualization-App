# ATLAS: Advancing Traffic Lights Algorithm System

## Project Overview
ATLAS (Advancing Traffic Lights Algorithm System) is an intelligent, algorithm-driven traffic light simulator designed to improve urban road management. Built to address the severe traffic congestion and road safety issues prevalent in major urban centers like Metro Manila, this system replaces outdated, static traffic timers with dynamic, real-time algorithms. 

By calculating a dynamic "Priority Score" based on vehicle queue lengths and average movement speeds, ATLAS efficiently distributes green light time to the lanes that need it most, minimizing idle time and maximizing overall traffic flow.

## Current Development Phase
This repository houses the Phase 1 Minimum Viable Product (MVP). It is a Java-based Command-Line Interface (CLI) application built using Object-Oriented Programming principles to validate the core mathematical logic, priority scaling, and safety constraints of the ATLAS algorithm.
## M2 • Bounded green allocation

Build from the repository root with a full JDK 21 or newer and Maven. The project targets Java 21.

~~~powershell
mvn clean test
java -cp target/classes AtlasCLI
~~~

The existing terminal interface accepts a phase count, then a label, queue length and average speed per phase. For a four-phase demo enter North, East, South and West with queue lengths 97, 1, 1, 1 respectively and speed 0 for all. The expected green durations are 55, 15, 15 and 15 seconds. Four 5-second clearances bring the cycle to 120 seconds.

### Current behavior

The score-only API is atlas.Allocator.allocate(List<ScoredPhase>, TimingConfig). It preserves input order and rejects blank or repeated labels (ignoring case and outer whitespace), negative or nonfinite scores, and infeasible timing settings. The default cycle lasts 120 seconds with 5 seconds of clearance per phase, a 15-second minimum and an 80-second maximum. This permits 2–6 phases.

For each round, distribute the remaining green budget in proportion to active scores. Normalize by the current maximum before summing. If every active score is zero, share the remainder equally. Compare the time needed to meet minima with the surplus above maxima. Freeze only the side with the larger violation, then repeat. If the difference is within 1e-9 seconds, clamp and finish. Final bounds and cycle duration are checked to 1e-6 seconds. Complexity is O(n²) time and O(n) memory.

The CLI uses the existing Phase formula with queue weight 0.8 and reference speed 40 km/h. Higher speeds increase this score slightly. Equal zero speeds make scores proportional to queue lengths. D03 (final scoring model) and D07 (final input format) remain open. This simulator has no measured wait-time benefit yet.

### Regression coverage

The legacy test package preserves the M1 calculation and its test-only Phase. The two baseline tests expect 145 and 122.5 seconds. The production allocator must return 120 seconds for the same two scenarios. The remaining tests cover invalid data, a real Phase integration case, score extremes, both bounds, and 20,000 seeded property scenarios. The Maven suite has six JUnit test methods. All generated build files belong in target/.
