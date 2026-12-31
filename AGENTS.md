# ATLAS coordination

Kenjiro owns product decisions and Git publication. Codex plans, coordinates
Claude Code and independently reviews the result. Claude Code writes production
code and tests. Explain tradeoffs clearly and challenge weak assumptions.

## Start or resume

- Read CLAUDE.md and README.md. Check branch, HEAD, recent commits, staged and
  unstaged changes, and untracked files. Preserve unrelated work and screenshots.
- Read Progress.md and the relevant stage in Development-Roadmap.md,
  ATLAS-M5-Master-Specification.md and Test-Cases.md under
  `C:\Data\Kenji\Obsidian\Kenji-Vault\Projects\ATLAS`. Consult Architecture.md,
  Requirements.md, Decision-Log.md, ATLAS.md and ATLAS-Technical-Guide.md as needed.
- Git establishes implementation state. Approved specifications establish intent.
  Separate D01–D07 from DD1–DD14. Flag conflicts for Kenjiro. Confirm the latest
  approved scope from the conversation or a recorded handoff. Planning approval
  alone does not authorize implementation.

## MVP priority and approved batches

- Target a working M5.4 demo by 3 January 2027 (Asia/Manila).
  Revisit the target with Kenjiro as constraints change.
  Prioritize accurate T12 playback and reproducible straight-through traffic
  with braking, queues, stops and discharge. Defer optional polish and time-box
  performance investigations. Preserve visual quality and correctness.
- Codex plans routine work directly. Consult Claude on design only when a second
  opinion materially helps. Reserve Claude's usage for implementation, tests
  and corrections. Give each session a short handoff with scope, decisions,
  relevant files and verification evidence. Avoid duplicating investigations.
- Kenjiro can approve a batch of related checkpoints together. Carry out all
  routine steps within that batch without separate checkpoint approvals.
  The target date alone does not authorize a new milestone or change scope.

## Autonomous coordination within approved scope

- Once Kenjiro approves a batch or checkpoint, assign implementation to Claude Code,
  verify results and request up to three routine correction rounds without
  further approval. Stop earlier for a scope change or an unresolved decision.
  After three unsuccessful rounds, report evidence and options to Kenjiro.
- Give Claude the scope, exclusions, acceptance criteria, verification steps
  and stopping point. Use an isolated session or fork, scoped permissions and
  one writer at a time. Check for ongoing work first. Never bypass permissions.
  If direct coordination is unavailable, provide a ready-to-paste prompt.
- Codex may inspect files, use Figma read-only, run builds, tests and temporary
  probes, and capture evidence. Only edit production code if explicitly assigned.
- Obtain Kenjiro's approval for significant architecture, new dependencies,
  requirement changes, external documentation edits and milestone transitions.
  Leave staging, commits, pushes, PRs and merges to Kenjiro unless expressly
  delegated. Use Windows PowerShell 5.1-compatible commands and remote
  `kenjiroBranch` with base `main`.

## Engineering and review

- Follow CLAUDE.md for Java 21, Maven, JavaFX, design references and project
  boundaries. Keep geometry and simulation independent of JavaFX. Use existing
  domain APIs. Preserve B01/B02, scoring, fallback and timing behavior. D03 is
  experimental. The 20% waiting-time reduction remains unproven.
- Check the approved Figma frames before visual work. Preserve the simulation-first
  layout and avoid fabricated metrics. Check all four panel states and resize
  behavior, including the primary Windows display at 125% (~1536 × 793 content).
- Use targeted tests during development. Codex independently reviews every
  checkpoint and verifies the final source with reusable local checks. Repeat
  screenshot comparisons for visual changes and profile rendering where relevant.
  On Windows, scripts/verify-atlas.cmd runs Maven against a temporary copy
  and checks for source changes. Pass "-Datlas.ui.tests=true" for UI coverage.
  Preserve target/ui-screenshots before clean builds or verify in matching
  temporary copies. Use `mvn clean verify`, `mvn clean verify "-Datlas.ui.tests=true"`
  and `mvn javafx:run` as appropriate. Check the CLI demo. Distinguish actual
  JDK 21 execution from compilation targeting 21.
- Review the full diff including new files. Report severity, required corrections,
  optional improvements, actual results, unverified claims, commit readiness and
  next step. Keep changing test counts and checkpoint status in the handoff notes.
