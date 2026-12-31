package atlas.ui;

import atlas.road.Approach;
import atlas.road.RoadLayout;
import atlas.road.RoadPreset;
import atlas.simulation.ArmDemand;
import atlas.simulation.RoadScenario;
import atlas.simulation.ScenarioDraft;
import atlas.simulation.ScenarioDraft.Check;
import atlas.simulation.VehicleMix;
import atlas.simulation.VehiclePreset;
import atlas.simulation.VehicleType;
import atlas.ui.DemandField.Part;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What the road editor works on: a draft of a road and its traffic, which may have problems, and what was
 * applied last, which never has any. Both are kept while the editor is closed. Uses no JavaFX classes.
 */
final class RoadEditorModel {
    /** The parts of the editor, of which one is on screen. */
    enum Tab {
        ROAD("Road"), VEHICLES("Vehicles"), DEMAND("Demand");

        private final String title;

        Tab(String title) {
            this.title = title;
        }

        String title() {
            return title;
        }
    }

    /** @param arm null for the fields that are about all arms */
    private record DemandEntry(DemandField field, Approach arm) {}

    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d{1,3}");

    private Tab tab = Tab.ROAD;
    private ScenarioDraft draft = ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout());
    private Check check = draft.check();
    /** Advice about typed text that is not in the draft, because no road can have such a measurement. */
    private final Map<RoadDimension, String> entryProblems = new EnumMap<>(RoadDimension.class);
    /** The same for the shares of the vehicles. */
    private final Map<VehicleType, String> shareProblems = new EnumMap<>(VehicleType.class);
    /** Text typed for the demand that cannot be used. Kept as it is, because it may be for another arm. */
    private final Map<DemandEntry, String> unusableDemand = new LinkedHashMap<>();
    private Approach arm = Approach.NORTH;
    private ScenarioDraft appliedDraft;
    private RoadScenario applied;
    private Runnable onChange = () -> {};

    void setOnChange(Runnable action) {
        onChange = action;
    }

    ScenarioDraft draft() {
        return draft;
    }

    Tab tab() {
        return tab;
    }

    void selectTab(Tab tab) {
        this.tab = tab;
        onChange.run();
    }

    /** The arm whose lanes are being edited. */
    Approach arm() {
        return arm;
    }

    void selectArm(Approach arm) {
        this.arm = arm;
        onChange.run();
    }

    void edit(UnaryOperator<ScenarioDraft> change) {
        setDraft(change.apply(draft));
        onChange.run();
    }

    void editRoad(UnaryOperator<RoadLayout> change) {
        edit(before -> before.withRoad(change.apply(before.road())));
    }

    private void setDraft(ScenarioDraft changed) {
        if (changed.equals(draft)) return;
        draft = changed;
        check = changed.check();
    }

    /** Replaces the road and its measurements that could not be used. The phases and vehicles stay. */
    void usePreset(RoadPreset preset) {
        entryProblems.clear();
        editRoad(road -> preset.layout());
    }

    /** Changes a measurement if the text is one, and otherwise remembers what is wrong with it. */
    void enter(RoadDimension dimension, String text) {
        dimension.parse(text).ifPresentOrElse(metres -> {
            entryProblems.remove(dimension);
            setDraft(draft.withRoad(dimension.on(draft.road(), metres)));
        }, () -> entryProblems.put(dimension, dimension.advice()));
        onChange.run();
    }

    /** What is wrong with the text typed for a measurement, or null. */
    String entryProblem(RoadDimension dimension) {
        return entryProblems.get(dimension);
    }

    /** Replaces all shares and any text for them that could not be used. The road stays. */
    void useVehicles(VehiclePreset preset) {
        shareProblems.clear();
        edit(before -> before.withVehicles(preset.mix()));
    }

    /** Changes the share of one type if the text is one, and otherwise remembers what is wrong with it. */
    void enterShare(VehicleType type, String text) {
        parseShare(text).ifPresentOrElse(percent -> {
            shareProblems.remove(type);
            setDraft(draft.withShare(type, percent));
        }, () -> shareProblems.put(type, VehicleMix.rangeAdvice(type)));
        onChange.run();
    }

    /** The typed percentage, or empty if it is not a whole number from 0 to 100. */
    static OptionalInt parseShare(String text) {
        String number = text.strip();
        if (!WHOLE_NUMBER.matcher(number).matches()) return OptionalInt.empty();
        int percent = Integer.parseInt(number);
        return percent <= VehicleMix.TOTAL ? OptionalInt.of(percent) : OptionalInt.empty();
    }

    /** What is wrong with the text typed for a share, or null. */
    String shareProblem(VehicleType type) {
        return shareProblems.get(type);
    }

    /** Whether the shares can be used, apart from whether the vehicles fit the road. */
    boolean sharesAddUp() {
        return shareProblems.isEmpty() && VehicleMix.total(draft.shares()) == VehicleMix.TOTAL;
    }

    private DemandEntry entry(DemandField field) {
        return new DemandEntry(field, field.part().perArm() ? arm : null);
    }

    /**
     * Changes a number of the demand if the text is one, and otherwise remembers the text. Fields that are
     * about one arm change the one that is being edited.
     */
    void enterDemand(DemandField field, String text) {
        field.parse(text).ifPresentOrElse(value -> {
            unusableDemand.remove(entry(field));
            setDraft(draft.withDemand(field.on(draft, arm, value)));
        }, () -> unusableDemand.put(entry(field), text));
        onChange.run();
    }

    /** The text typed for a number of the demand if it cannot be used, or null. */
    String unusableDemand(DemandField field) {
        return unusableDemand.get(entry(field));
    }

    /** Lets the turn shares of the arm being edited follow what the road permits again. */
    void useUsualShares() {
        Part.TURNS.fields().forEach(field -> unusableDemand.remove(entry(field)));
        edit(before -> before.withDemand(before.demand().withArm(arm, was -> was.withTurns(Map.of()))));
    }

    /** The total of the turn shares of the arm being edited, in percent. */
    long turnTotal() {
        return Part.TURNS.fields().stream().mapToLong(field -> field.of(draft, arm)).sum();
    }

    /** Whether the turn shares of the arm being edited can be used, apart from whether the road permits them. */
    boolean turnsAddUp() {
        return turnTotal() == ArmDemand.TOTAL
                && Part.TURNS.fields().stream().allMatch(field -> unusableDemand(field) == null);
    }

    /** What has to change before the draft can be applied. */
    List<String> problems() {
        List<String> demandProblems = unusableDemand.keySet().stream()
                .map(entry -> entry.field().advice(entry.arm())).toList();
        return Stream.of(entryProblems.values(), shareProblems.values(), demandProblems, check.problems())
                .flatMap(problems -> problems.stream()).toList();
    }

    Check check() {
        return check;
    }

    boolean canApply() {
        return problems().isEmpty();
    }

    /** Whether the draft is exactly what was applied last. */
    boolean isApplied() {
        return entryProblems.isEmpty() && shareProblems.isEmpty() && unusableDemand.isEmpty()
                && draft.equals(appliedDraft);
    }

    /** @throws IllegalStateException if there are problems. What was applied before then stays. */
    void apply() {
        if (!canApply()) throw new IllegalStateException(String.join(" ", problems()));
        applied = draft.build();
        appliedDraft = draft;
        onChange.run();
    }

    /** Goes back to what was applied last. Does nothing if that is nothing. */
    void undo() {
        if (appliedDraft == null) return;
        entryProblems.clear();
        shareProblems.clear();
        unusableDemand.clear();
        setDraft(appliedDraft);
        onChange.run();
    }

    /** The checked road, phases and traffic that were applied last, for playback, or null. */
    RoadScenario applied() {
        return applied;
    }

    /** The draft that {@link #applied} was built from, or null. */
    ScenarioDraft appliedDraft() {
        return appliedDraft;
    }

    String status() {
        int count = problems().size();
        if (count > 0) return count == 1 ? "1 thing to fix" : count + " things to fix";
        return isApplied() ? "Applied" : "Ready to apply";
    }

    /**
     * The preset to show as chosen, or null. None is while a typed measurement cannot be used, so that the
     * same preset can be chosen again to replace the text.
     */
    RoadPreset chosenPreset() {
        return entryProblems.isEmpty() ? presetOf(draft.road()) : null;
    }

    /** The same for the vehicles and the text typed for their shares. */
    VehiclePreset chosenVehicles() {
        return shareProblems.isEmpty() ? vehiclePresetOf(draft) : null;
    }

    /** The preset that a road is exactly like, or null. */
    static RoadPreset presetOf(RoadLayout road) {
        for (RoadPreset preset : RoadPreset.values()) if (preset.layout().equals(road)) return preset;
        return null;
    }

    /** The preset that the shares of a draft are exactly like, or null. */
    static VehiclePreset vehiclePresetOf(ScenarioDraft draft) {
        for (VehiclePreset preset : VehiclePreset.values())
            if (preset.mix().shares().equals(draft.shares())) return preset;
        return null;
    }
}
