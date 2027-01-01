package atlas.simulation;

import atlas.TimingConfig;
import atlas.road.Approach;
import atlas.road.LayoutProblem;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.Turn;
import atlas.simulation.PathConflicts.Conflict;
import atlas.simulation.VehicleFit.Fault;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * A road, the phases of its signals and the traffic that uses it, which fit together: every movement that
 * the road permits is released by exactly one phase, nothing in a phase conflicts, the phases fit the
 * cycle, all of the vehicles fit the road, and nobody needs a turn that is not permitted.
 *
 * @param phases in the order of the cycle. Unmodifiable.
 * @param demand how much traffic there is and when it arrives
 */
public record RoadScenario(RoadLayout road, List<SignalGroup> phases, VehicleMix vehicles, Demand demand) {
    public static final int MIN_PHASES = 2;
    public static final int MAX_PHASES = 6;

    /** @throws IllegalArgumentException if they do not fit together, saying why */
    public RoadScenario {
        phases = List.copyOf(phases);
        List<String> problems = roadProblems(road);
        if (problems.isEmpty())
            problems = phaseProblems(road, phases.stream().map(PhaseDraft::of).toList(), new PathConflicts(road));
        if (problems.isEmpty())
            problems = VehicleFit.faults(road, phases, vehicles.types()).stream().map(Fault::message).toList();
        if (problems.isEmpty()) problems = demand.problems(road);
        if (!problems.isEmpty()) throw new IllegalArgumentException(String.join(" ", problems));
    }

    /** With the usual demand. */
    public RoadScenario(RoadLayout road, List<SignalGroup> phases, VehicleMix vehicles) {
        this(road, phases, vehicles, Demand.USUAL);
    }

    /** With cars only, as in the demonstrations. */
    public RoadScenario(RoadLayout road, List<SignalGroup> phases) {
        this(road, phases, VehiclePreset.CARS_ONLY.mix());
    }

    /** A new playback of one cycle, paused at the start. All of them show the same traffic. */
    public DemoPlayback playback() {
        return playback(CycleMode.SINGLE);
    }

    /** A new playback, paused at the start. Each mode always shows the same run. */
    public DemoPlayback playback(CycleMode mode) {
        ScenarioRuns runs = new ScenarioRuns(this);
        return switch (mode) {
            case SINGLE -> new DemoPlayback(runs);
            case FIXED -> new DemoPlayback(runs::fixed);
            case ADAPTIVE -> new DemoPlayback(runs::adaptive);
        };
    }

    /** The movements that at least one lane permits, by arm and then from left to right. */
    public static List<Movement> movements(RoadLayout road) {
        return Stream.of(Approach.values()).flatMap(approach -> Stream.of(Turn.values())
                .filter(turn -> road.arm(approach).inbound().stream()
                        .anyMatch(lane -> lane.targets().containsKey(turn)))
                .map(turn -> new Movement(approach, turn))).toList();
    }

    static List<String> roadProblems(RoadLayout road) {
        return road.problems().stream().map(LayoutProblem::message).toList();
    }

    /** What has to change before the phases can be used on a road that has no problems itself. */
    static List<String> phaseProblems(RoadLayout road, List<PhaseDraft> phases, PathConflicts conflicts) {
        List<String> problems = new ArrayList<>();
        if (phases.size() < MIN_PHASES || phases.size() > MAX_PHASES)
            problems.add("A cycle needs " + MIN_PHASES + " to " + MAX_PHASES + " phases, not " + phases.size() + ".");
        else if (!fitsCycle(phases.size()))
            problems.add("The cycle has no room for " + phases.size() + " phases. Use another number.");

        List<Movement> permitted = movements(road);
        Set<String> labels = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (PhaseDraft phase : phases) {
            if (!labels.add(phase.label())) problems.add("Two phases are called " + phase.label() + ".");
            if (phase.movements().isEmpty())
                problems.add(phase.label() + " has no movement. Give it one or use fewer phases.");
            for (Movement movement : phase.movements())
                if (!permitted.contains(movement))
                    problems.add(phase.label() + " releases " + RoadNames.of(movement) + ", which no lane permits.");
        }
        for (Movement movement : permitted) {
            long times = phases.stream().flatMap(phase -> phase.movements().stream())
                    .filter(movement::equals).count();
            if (times == 0) problems.add(RoadNames.of(movement) + " has no phase. Choose one for it.");
            if (times > 1) problems.add(RoadNames.of(movement) + " is released more than once.");
        }
        for (PhaseDraft phase : phases) {
            List<Conflict> found = conflicts.among(phase.movements().stream().distinct().toList());
            if (!found.isEmpty()) problems.add(describe(phase, found));
        }
        return problems;
    }

    private static boolean fitsCycle(int phases) {
        try {
            TimingConfig.DEFAULT.budget(phases);
            return true;
        } catch (IllegalArgumentException infeasible) {
            return false;
        }
    }

    /** Names the first conflict only, as one wrong choice can cause many. */
    private static String describe(PhaseDraft phase, List<Conflict> conflicts) {
        Movement first = conflicts.getFirst().first();
        Movement second = conflicts.getFirst().second();
        String message = first.equals(second)
                ? phase.label() + " releases lanes for " + RoadNames.of(first)
                        + " that come too close to each other. Change their outbound lanes."
                : phase.label() + " releases " + RoadNames.of(first) + " and " + RoadNames.of(second)
                        + " together, but their paths " + (first.compatibleWith(second) ? "come too close" : "cross")
                        + ". Give one of them another phase.";
        int more = conflicts.size() - 1;
        if (more == 0) return message;
        return message + " " + more + (more == 1 ? " more pair conflicts." : " more pairs conflict.");
    }
}
