package atlas.simulation;

import static atlas.simulation.RoadScenario.MAX_PHASES;
import static atlas.simulation.RoadScenario.MIN_PHASES;

import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.RoadLayout;
import atlas.road.Turn;
import atlas.simulation.VehicleFit.Fault;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.DoubleFunction;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;

/**
 * A road, its phases and its traffic while they are being edited. It is immutable: each {@code with}
 * method returns a changed copy. It may have problems, so that edits which belong together can be made one
 * by one. {@link #check} says what is left to do and {@link #build} gives the finished scenario.
 *
 * @param customPhases how many phases there are if the scheme is CUSTOM
 * @param assignments the phase of each movement if the scheme is CUSTOM, counting from 0. They are kept
 *     while another scheme is used or the road does not permit the movement. Unmodifiable.
 * @param shares of the vehicles in percent, as in {@link VehicleMix}, but they may have another total.
 *     Unmodifiable.
 * @param demand how much traffic there is. Its turn shares may not suit the road.
 */
public record ScenarioDraft(RoadLayout road, PhaseScheme scheme, int customPhases,
        Map<Movement, Integer> assignments, Map<VehicleType, Integer> shares, Demand demand) {
    private static final int USUAL_PHASES = 4;
    /** The steps in which larger measurements are tried for vehicles that do not fit. */
    private static final double RADIUS_STEP = 0.5;
    private static final double LANE_WIDTH_STEP = 0.25;

    /**
     * @param problems what has to change, for display. Unmodifiable.
     * @param phases empty if there are problems. Unmodifiable.
     */
    public record Check(List<String> problems, List<SignalGroup> phases) {
        public Check {
            problems = List.copyOf(problems);
            phases = List.copyOf(phases);
        }
    }

    public ScenarioDraft {
        Objects.requireNonNull(road, "road");
        Objects.requireNonNull(scheme, "scheme");
        if (customPhases < MIN_PHASES || customPhases > MAX_PHASES)
            throw new IllegalArgumentException("There must be " + MIN_PHASES + " to " + MAX_PHASES
                    + " phases: " + customPhases);
        assignments = Map.copyOf(assignments);
        for (int phase : assignments.values())
            if (phase < 0 || phase >= customPhases) throw new IllegalArgumentException("No phase " + phase);
        shares = VehicleMix.checked(shares);
        Objects.requireNonNull(demand, "demand");
    }

    /** Starts with the phases that the advanced demonstration uses, with cars only and the usual demand. */
    public static ScenarioDraft of(RoadLayout road) {
        return new ScenarioDraft(road, PhaseScheme.PROTECTED_LEFTS, USUAL_PHASES, Map.of(),
                VehiclePreset.CARS_ONLY.mix().shares(), Demand.USUAL);
    }

    public ScenarioDraft withRoad(RoadLayout road) {
        return new ScenarioDraft(road, scheme, customPhases, assignments, shares, demand);
    }

    public ScenarioDraft withVehicles(VehicleMix mix) {
        return new ScenarioDraft(road, scheme, customPhases, assignments, mix.shares(), demand);
    }

    public ScenarioDraft withDemand(Demand demand) {
        return new ScenarioDraft(road, scheme, customPhases, assignments, shares, demand);
    }

    /**
     * Changes the share of one type and leaves the others as they are.
     *
     * @throws IllegalArgumentException if it is not from 0 to 100
     */
    public ScenarioDraft withShare(VehicleType type, int percent) {
        Map<VehicleType, Integer> changed = new HashMap<>(shares);
        changed.put(type, percent);
        return new ScenarioDraft(road, scheme, customPhases, assignments, changed, demand);
    }

    /** The first change to CUSTOM starts from the phases there are. Later ones bring back the last choices. */
    public ScenarioDraft withScheme(PhaseScheme scheme) {
        if (scheme != PhaseScheme.CUSTOM || !assignments.isEmpty())
            return new ScenarioDraft(road, scheme, customPhases, assignments, shares, demand);
        List<PhaseDraft> phases = phases(new PathConflicts(road));
        Map<Movement, Integer> start = new HashMap<>();
        for (int i = 0; i < phases.size(); i++)
            for (Movement movement : phases.get(i).movements()) start.put(movement, i);
        return new ScenarioDraft(road, scheme, Math.clamp(phases.size(), MIN_PHASES, MAX_PHASES), start, shares,
                demand);
    }

    /** Movements of a phase that no longer exists are left without one. */
    public ScenarioDraft withCustomPhases(int count) {
        Map<Movement, Integer> kept = new HashMap<>(assignments);
        kept.values().removeIf(phase -> phase >= count);
        return new ScenarioDraft(road, scheme, count, kept, shares, demand);
    }

    /** @param phase counting from 0 */
    public ScenarioDraft withPhase(Movement movement, int phase) {
        Map<Movement, Integer> changed = new HashMap<>(assignments);
        changed.put(movement, phase);
        return new ScenarioDraft(road, scheme, customPhases, changed, shares, demand);
    }

    /**
     * Problems of the road come first and hide those of the phases and of how the vehicles fit, which
     * depend on it. The total of the shares and the demand are always checked.
     */
    public Check check() {
        List<String> problems = new ArrayList<>(RoadScenario.roadProblems(road));
        List<SignalGroup> phases = List.of();
        if (problems.isEmpty()) {
            phases = checkedPhases(problems);
            List<Fault> faults = VehicleFit.faults(road, phases, shares.keySet());
            if (!faults.isEmpty()) problems.add(describe(faults, problems.isEmpty()));
        }
        problems.addAll(VehicleMix.problems(shares));
        problems.addAll(demand.problems(road));
        return new Check(problems, problems.isEmpty() ? phases : List.of());
    }

    /** The phases on a road without problems, or none if they have problems, which are added to the list. */
    private List<SignalGroup> checkedPhases(List<String> problems) {
        PathConflicts conflicts = new PathConflicts(road);
        List<PhaseDraft> phases = phases(conflicts);
        List<String> found = RoadScenario.phaseProblems(road, phases, conflicts);
        problems.addAll(found);
        return found.isEmpty() ? phases.stream().map(PhaseDraft::group).toList() : List.of();
    }

    /**
     * Says what does not fit and which measurements would help. Each of them has been tried and is enough
     * on its own. The shares are left to the user.
     */
    private String describe(List<Fault> faults, boolean phasesFit) {
        Set<VehicleType> types = EnumSet.noneOf(VehicleType.class);
        faults.forEach(fault -> types.addAll(fault.types()));
        List<String> remedies = new ArrayList<>();
        firstFitting(road.cornerRadius(), RADIUS_STEP, RoadLayout.MAX_CORNER_RADIUS, road::withCornerRadius,
                types, phasesFit).ifPresent(wider ->
                        remedies.add("a corner radius of " + RoadNames.metres(wider.cornerRadius()) + " m"));
        firstFitting(road.laneWidth(), LANE_WIDTH_STEP, RoadLayout.MAX_LANE_WIDTH, road::withLaneWidth,
                types, phasesFit).ifPresent(wider ->
                        remedies.add("a lane width of " + RoadNames.metres(wider.laneWidth()) + " m"));
        return faults.stream().map(Fault::message).collect(Collectors.joining(" "))
                + " Use " + (remedies.isEmpty() ? "wider lanes and corners" : String.join(" or ", remedies))
                + ", or set the share" + (types.size() == 1 ? "" : "s") + " of " + VehicleFit.names(types)
                + " to 0 %.";
    }

    private Optional<RoadLayout> firstFitting(double current, double step, double max,
            DoubleFunction<RoadLayout> change, Set<VehicleType> types, boolean phasesFit) {
        return DoubleStream.iterate((Math.floor(current / step) + 1) * step, value -> value <= max,
                        value -> value + step)
                .mapToObj(change).filter(wider -> fitsOn(wider, types, phasesFit)).findFirst();
    }

    /** @param types those that do not fit now, which quickly rule out most roads */
    private boolean fitsOn(RoadLayout other, Set<VehicleType> types, boolean phasesFit) {
        if (!VehicleFit.faults(other, List.of(), types).isEmpty()) return false;
        List<String> problems = new ArrayList<>();
        List<SignalGroup> phases = withRoad(other).checkedPhases(problems);
        return (problems.isEmpty() || !phasesFit)
                && VehicleFit.faults(other, phases, shares.keySet()).isEmpty();
    }

    /** @throws IllegalStateException if there are problems */
    public RoadScenario build() {
        Check check = check();
        if (!check.problems().isEmpty()) throw new IllegalStateException(String.join(" ", check.problems()));
        return new RoadScenario(road, check.phases(), new VehicleMix(shares), demand);
    }

    private List<PhaseDraft> phases(PathConflicts conflicts) {
        List<PhaseDraft> phases = new ArrayList<>();
        switch (scheme) {
            case SEQUENTIAL -> {
                for (Approach approach : Approach.values()) addArm(phases, approach);
            }
            case PROTECTED_LEFTS -> {
                addProtectedLefts(phases, Approach.NORTH, "NS", "N and S");
                addProtectedLefts(phases, Approach.EAST, "EW", "E and W");
            }
            case OPPOSING -> {
                addOpposing(phases, conflicts, Approach.NORTH, "NS", "N and S");
                addOpposing(phases, conflicts, Approach.EAST, "EW", "E and W");
            }
            case CUSTOM -> {
                for (int i = 0; i < customPhases; i++) {
                    Integer phase = i;
                    List<Movement> movements = movements(movement -> phase.equals(assignments.get(movement)));
                    phases.add(new PhaseDraft("Phase " + (i + 1),
                            movements.stream().map(RoadNames::of).collect(Collectors.joining(", ")), movements));
                }
            }
        }
        return phases;
    }

    private List<Movement> movements(Predicate<Movement> choice) {
        return RoadScenario.movements(road).stream().filter(choice).toList();
    }

    private void addArm(List<PhaseDraft> phases, Approach approach) {
        String name = RoadNames.of(approach);
        add(phases, name, "All traffic from " + name, movements(movement -> movement.approach() == approach));
    }

    private void addProtectedLefts(List<PhaseDraft> phases, Approach approach, String axis, String arms) {
        List<Movement> both = opposing(approach);
        add(phases, axis + " thru", "Straight and right, " + arms,
                both.stream().filter(movement -> movement.turn() != Turn.LEFT).toList());
        add(phases, axis + " left", "Protected left, " + arms,
                both.stream().filter(movement -> movement.turn() == Turn.LEFT).toList());
    }

    private void addOpposing(List<PhaseDraft> phases, PathConflicts conflicts, Approach approach,
            String axis, String arms) {
        List<Movement> both = opposing(approach);
        if (conflicts.among(both).isEmpty()) {
            add(phases, axis, "All traffic from " + arms, both);
        } else {
            addArm(phases, approach);
            addArm(phases, Turn.STRAIGHT.exit(approach));
        }
    }

    private List<Movement> opposing(Approach approach) {
        return movements(movement -> movement.approach() == approach
                || movement.approach() == Turn.STRAIGHT.exit(approach));
    }

    /** Leaves out phases that nobody needs, such as one for left turns where none are permitted. */
    private static void add(List<PhaseDraft> phases, String label, String description, List<Movement> movements) {
        if (!movements.isEmpty()) phases.add(new PhaseDraft(label, description, movements));
    }
}
