# ATLAS
Build with Maven targeting Java 21. Run mvn test and report the actual results. Use src/main/java/atlas for score-only timing. Keep the `atlas.cli` adapter separate from allocation. Preserve the B01/B02 historical behavior under src/test/java/legacy. D03 is accepted (2026-12-29) as an experimental, unvalidated model: P = Q * (1 + alpha * D), V_ref = 40, alpha = 0.5, scenario-wide queue-only fallback; keep scoring in ScoringConfig, apart from TimingConfig. The original formula in `atlas.baseline` (Phase/TrafficLightAlgorithm) is a comparison baseline only. Manually typed speeds are previous-cycle averages. D07 is accepted: interactive console prompts are the input format; JSON scenarios are deferred to M6. Do not change scoring or timing defaults without recording the decision. Keep edits focused and preserve unrelated user work.

## M5 development

### Technology stack
- Keep Java 21 compatibility; use JavaFX 21.x through Maven.
- FXML for dashboard structure, external JavaFX CSS for styling.
- Canvas and AnimationTimer for simulation rendering.
- Keep layouts Scene Builder-compatible.

### Design reference
- Approved Figma dashboard: https://www.figma.com/design/dyszXWVsUM1xPYFKQroAXC/ATLAS?node-id=6-606
- Road layout: https://www.figma.com/design/dyszXWVsUM1xPYFKQroAXC/ATLAS?node-id=10-1328
- Inspect relevant frames with Figma MCP before implementing visual components. Retrieve only necessary frames.

### Visual design
- Simulation-first layout; professional, semi-realistic style.
- Collapsible Control Panel and Analytics Studio, both accessible from the top-right toolbar.
- Support the approved road presets and dedicated turns within the agreed milestone scope.
- Preserve visual hierarchy, spacing and readability; avoid unnecessary decoration.

### Architecture
- Keep simulation logic independent of JavaFX, and rendering separate from scoring and allocation.
- Reuse CyclePlan and existing domain classes; never duplicate traffic algorithms in UI controllers.
- Use named packages for new production classes.
- Keep animation time-based and frame-rate independent.
- Never block the JavaFX Application Thread.

### Verification
- Preserve existing regression tests.
- Run mvn clean verify after implementation changes.
- When configured, use mvn javafx:run for visual verification.
- Capture application screenshots and compare them with Figma.
- Verify resizing, controls, animation and interaction states.
- Report visual discrepancies honestly.

### Scope
- Do not change D03, scoring defaults or timing policies without an explicit decision.
- Do not implement M6 features prematurely.
- Do not claim the 20% waiting-time reduction is proven.
