package atlas.ui;

import atlas.road.Approach;
import atlas.road.Turn;
import atlas.simulation.ArmDemand;
import atlas.simulation.Demand;
import atlas.simulation.RoadNames;
import atlas.simulation.ScenarioDraft;
import atlas.simulation.Surge;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** The numbers of the demand that are typed in. All of them are whole numbers from 0. */
enum DemandField {
    QUEUE(Part.ARRIVALS, "Waiting at the start", "vehicles waiting at the start", ArmDemand.MAX_QUEUE,
            (draft, arm) -> draft.demand().arm(arm).queue(),
            (draft, arm, value) -> draft.demand().withArm(arm, was -> was.withQueue((int) value))),
    START_RATE(Part.ARRIVALS, "Arriving at first (/h)", "arrivals per hour at first", ArmDemand.MAX_RATE,
            (draft, arm) -> draft.demand().arm(arm).startRate(),
            (draft, arm, value) -> draft.demand().withArm(arm, was -> was.withRates((int) value, was.endRate()))),
    END_RATE(Part.ARRIVALS, "Arriving at the end (/h)", "arrivals per hour at the end", ArmDemand.MAX_RATE,
            (draft, arm) -> draft.demand().arm(arm).endRate(),
            (draft, arm, value) -> draft.demand().withArm(arm, was -> was.withRates(was.startRate(), (int) value))),
    LEFT(Part.TURNS, "Left (%)", "percentage turning left", ArmDemand.TOTAL,
            (draft, arm) -> share(draft, arm, Turn.LEFT),
            (draft, arm, value) -> withShare(draft, arm, Turn.LEFT, (int) value)),
    STRAIGHT(Part.TURNS, "Straight (%)", "percentage going straight", ArmDemand.TOTAL,
            (draft, arm) -> share(draft, arm, Turn.STRAIGHT),
            (draft, arm, value) -> withShare(draft, arm, Turn.STRAIGHT, (int) value)),
    RIGHT(Part.TURNS, "Right (%)", "percentage turning right", ArmDemand.TOTAL,
            (draft, arm) -> share(draft, arm, Turn.RIGHT),
            (draft, arm, value) -> withShare(draft, arm, Turn.RIGHT, (int) value)),
    SURGE_FROM(Part.SURGE, "From (s)", "Start of the surge in seconds", Surge.LATEST,
            (draft, arm) -> draft.demand().surge().from(),
            (draft, arm, value) -> draft.demand().withSurge(new Surge((int) value,
                    draft.demand().surge().to(), draft.demand().surge().extraPercent()))),
    SURGE_TO(Part.SURGE, "To (s)", "End of the surge in seconds", Surge.LATEST,
            (draft, arm) -> draft.demand().surge().to(),
            (draft, arm, value) -> draft.demand().withSurge(new Surge(draft.demand().surge().from(),
                    (int) value, draft.demand().surge().extraPercent()))),
    SURGE_EXTRA(Part.SURGE, "Extra arrivals (%)", "Extra arrivals during the surge in percent", Surge.MAX_EXTRA,
            (draft, arm) -> draft.demand().surge().extraPercent(),
            (draft, arm, value) -> draft.demand().withSurge(new Surge(draft.demand().surge().from(),
                    draft.demand().surge().to(), (int) value))),
    SEED(Part.SEED, "Seed", "Seed", Demand.MAX_SEED,
            (draft, arm) -> draft.demand().seed(),
            (draft, arm, value) -> draft.demand().withSeed(value));

    /** Fields that stand together in the editor. The first two parts are about one arm at a time. */
    enum Part {
        ARRIVALS, TURNS, SURGE, SEED;

        boolean perArm() {
            return this == ARRIVALS || this == TURNS;
        }

        List<DemandField> fields() {
            return Stream.of(DemandField.values()).filter(field -> field.part == this).toList();
        }
    }

    private interface Reader {
        long of(ScenarioDraft draft, Approach arm);
    }

    private interface Writer {
        Demand on(ScenarioDraft draft, Approach arm, long value);
    }

    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d{1,9}");

    private final Part part;
    private final String title;
    private final String description;
    private final long max;
    private final Reader reader;
    private final Writer writer;

    DemandField(Part part, String title, String description, long max, Reader reader, Writer writer) {
        this.part = part;
        this.title = title;
        this.description = description;
        this.max = max;
        this.reader = reader;
        this.writer = writer;
    }

    private static int share(ScenarioDraft draft, Approach arm, Turn turn) {
        return draft.demand().arm(arm).turnsOn(draft.road(), arm).get(turn);
    }

    /** Typing the number that is there already does not count as choosing shares. */
    private static Demand withShare(ScenarioDraft draft, Approach arm, Turn turn, int percent) {
        if (share(draft, arm, turn) == percent) return draft.demand();
        Map<Turn, Integer> shares = new EnumMap<>(draft.demand().arm(arm).turnsOn(draft.road(), arm));
        shares.put(turn, percent);
        return draft.demand().withArm(arm, was -> was.withTurns(shares));
    }

    Part part() {
        return part;
    }

    String title() {
        return title;
    }

    /** @param arm does not matter for the fields that are about all arms */
    long of(ScenarioDraft draft, Approach arm) {
        return reader.of(draft, arm);
    }

    /** The demand of a draft with this number changed. */
    Demand on(ScenarioDraft draft, Approach arm, long value) {
        return writer.on(draft, arm, value);
    }

    /** The typed number, or empty if the demand cannot have it. */
    OptionalLong parse(String text) {
        String number = text.strip();
        if (!WHOLE_NUMBER.matcher(number).matches()) return OptionalLong.empty();
        long value = Long.parseLong(number);
        return value <= max ? OptionalLong.of(value) : OptionalLong.empty();
    }

    /** What it is called outside of the editor's layout, such as "North, arrivals per hour at first". */
    String fullName(Approach arm) {
        return part.perArm() ? RoadNames.of(arm) + ", " + description : description;
    }

    /** What to do about a text that cannot be used. */
    String advice(Approach arm) {
        return fullName(arm) + ": enter a whole number from 0 to " + max + ".";
    }
}
