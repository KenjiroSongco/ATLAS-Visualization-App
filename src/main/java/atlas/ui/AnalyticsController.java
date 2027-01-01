package atlas.ui;

import static atlas.ui.AnalyticsTable.number;
import static atlas.ui.AnalyticsTable.text;
import static atlas.ui.AnalyticsTable.wrapped;
import static atlas.ui.AnalyticsText.NONE;
import static atlas.ui.AnalyticsText.count;
import static atlas.ui.AnalyticsText.decimal;
import static atlas.ui.AnalyticsText.seconds;

import atlas.Allocator.Round;
import atlas.SpeedSummary;
import atlas.simulation.CompletedCycle;
import atlas.simulation.DemoPlayback;
import atlas.simulation.DemoPlayback.State;
import atlas.simulation.LaneCoverage;
import atlas.simulation.PlanExplanation;
import atlas.simulation.RoadNames;
import atlas.simulation.RunEvent;
import atlas.simulation.TrafficAnalytics;
import atlas.simulation.TrafficTotals;
import atlas.simulation.TripSample;
import atlas.simulation.UnfinishedPage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Analytics Studio for applied roads: five views of what the simulation has recorded. Only the view on
 * screen is filled in, and nothing is asked for while the panel is closed. During playback that happens
 * about twice per simulated second, and at once after everything that the user does.
 */
public class AnalyticsController {
    enum View {
        OVERVIEW("Overview"), PERFORMANCE("Performance"), ALGORITHM("Algorithm"),
        VEHICLES("Vehicles & sensors"), EVENTS("Events");

        private final String title;

        View(String title) {
            this.title = title;
        }

        String title() {
            return title;
        }
    }

    /** Simulated time between two refreshes during playback. */
    static final long CADENCE_NANOS = 500_000_000;

    /** One phase in the chart. The bar is as long as its part of the green of all phases. */
    private record GreenRow(HBox box, Label name, DoubleProperty part, Label value) {}

    private final Map<View, ScrollPane> scrolls = new EnumMap<>(View.class);
    private final List<GreenRow> greens = new ArrayList<>();
    private View view = View.OVERVIEW;
    /** The phase that is explained, counting from 0. It stays chosen from cycle to cycle. */
    private int phase;
    private List<String> phaseLabels = List.of();
    private ChoiceButtons<Integer> phases;
    private BooleanProperty open;

    private DemoPlayback playback;
    /** Of the playback when it was last seen. It goes back after a restart or a replay. */
    private long lastNanos;
    /** When the view on screen was filled in. */
    private long shownTick;
    private int shownCycle;

    private AnalyticsTable traffic;
    private AnalyticsTable times;
    private AnalyticsTable trips;
    private AnalyticsTable lanes;
    private AnalyticsTable scores;
    private AnalyticsTable rounds;
    private AnalyticsTable vehicles;
    private AnalyticsTable sensors;
    private AnalyticsTable events;
    private AnalyticsTable cycles;
    private Pager vehiclePages;
    private Pager eventPages;

    @FXML private HBox analyticsTabs;
    @FXML private Label analyticsTime;
    @FXML private ScrollPane overviewScroll;
    @FXML private ScrollPane performanceScroll;
    @FXML private ScrollPane algorithmScroll;
    @FXML private ScrollPane vehiclesScroll;
    @FXML private ScrollPane eventsScroll;
    @FXML private GridPane overviewCards;
    @FXML private GridPane performanceCards;
    @FXML private GridPane algorithmCards;
    @FXML private GridPane vehicleCards;
    @FXML private GridPane eventCards;
    @FXML private Label greenUnit;
    @FXML private VBox greenRows;
    @FXML private Label throughputLabel;
    @FXML private GridPane trafficTable;
    @FXML private Label trafficNote;
    @FXML private GridPane timeTable;
    @FXML private Label timeNote;
    @FXML private GridPane tripTable;
    @FXML private Label tripNote;
    @FXML private Label delayNote;
    @FXML private FlowPane phaseChoice;
    @FXML private Label planBasis;
    @FXML private GridPane laneTable;
    @FXML private GridPane scoreTable;
    @FXML private Label roundNote;
    @FXML private GridPane roundTable;
    @FXML private Label vehicleRange;
    @FXML private Button vehiclesPrevious;
    @FXML private Button vehiclesNext;
    @FXML private GridPane vehicleTable;
    @FXML private Label unfinishedNote;
    @FXML private Label sensorNote;
    @FXML private GridPane sensorTable;
    @FXML private Label eventRange;
    @FXML private Button eventsPrevious;
    @FXML private Button eventsNext;
    @FXML private GridPane eventTable;
    @FXML private GridPane cycleTable;
    @FXML private Label cycleNote;

    @FXML private void initialize() {
        // How the two cards share the width, and below which width they are stacked instead.
        prepare(View.OVERVIEW, overviewScroll, overviewCards, 32, 600);
        prepare(View.PERFORMANCE, performanceScroll, performanceCards, 50, 900);
        prepare(View.ALGORITHM, algorithmScroll, algorithmCards, 45, 1100);
        prepare(View.VEHICLES, vehiclesScroll, vehicleCards, 58, 1260);
        prepare(View.EVENTS, eventsScroll, eventCards, 66, 900);

        traffic = new AnalyticsTable(trafficTable, text("From"), number("Generated"), number("Outside"),
                number("On road"), number("Completed"), number("Slow"), number("Queued"));
        trafficNote.setText("Generated = outside + on road + completed. Queued now = outside + slow, "
                + "where slow is 5 km/h or less on the road.");
        times = new AnalyticsTable(timeTable, text("Time since arrival"), number("Total"), number("Per vehicle"));
        trips = new AnalyticsTable(tripTable, text("From arrival to exit"), number("Mean"), number("P50"),
                number("P95"));
        lanes = new AnalyticsTable(laneTable, text("Lane"), number("Queue"), number("Outside"),
                number("Speed (km/h)"), number("Weight"), number("Score"));
        scores = new AnalyticsTable(scoreTable, text("Step"), number("Value"));
        rounds = new AnalyticsTable(roundTable, text("Round"), number("To share (s)"), number("By score (s)"),
                number("Green (s)"), text("Result"));
        vehicles = new AnalyticsTable(vehicleTable, text("ID"), text("Route"), text("Type"), text("Place"),
                number("Outside"), number("Slow"), number("Stopped"), number("Moving"), number("Stops"));
        unfinishedNote.setText("Seconds since arrival, the starting queue first. Stopped is part of slow. Outside, "
                + "slow and moving do not overlap. Standing in the starting queue is not a stop.");
        sensors = new AnalyticsTable(sensorTable, text("Phase and lane"), number("Mean km/h"), number("Samples"),
                number("Empty"), number("Lost"), number("Readings"));
        events = new AnalyticsTable(eventTable, text("Event"), number("Cycle"), text("Phase"), number("Start (s)"),
                number("Duration (s)"), wrapped("Details"));
        cycles = new AnalyticsTable(cycleTable, text("Seconds"), number("This cycle"), number("Cycle before"));
        cycleNote.setText("An overrun holds all red until the junction is clear. It makes the cycle longer and "
                + "leaves every green as planned.");

        vehiclePages = new Pager(vehicleRange, vehiclesPrevious, vehiclesNext, this::refresh);
        eventPages = new Pager(eventRange, eventsPrevious, eventsNext, this::refresh);
        new ChoiceButtons<>(analyticsTabs, "analytics", List.of(View.values()), View::title,
                view -> view.title() + " analytics", this::choose).select(view);
    }

    private void prepare(View view, ScrollPane scroll, GridPane cards, double firstPercent, double stackedBelow) {
        scrolls.put(view, scroll);
        for (Node card : cards.getChildren()) GridPane.setVgrow(card, Priority.ALWAYS);
        arrange(cards, firstPercent, false);
        scroll.widthProperty().addListener((property, was, now) -> {
            boolean stacked = now.doubleValue() < stackedBelow;
            if (stacked != (cards.getColumnConstraints().size() == 1)) arrange(cards, firstPercent, stacked);
        });
    }

    private static void arrange(GridPane cards, double firstPercent, boolean stacked) {
        cards.getColumnConstraints().clear();
        for (double percent : stacked ? new double[] {100} : new double[] {firstPercent, 100 - firstPercent}) {
            var column = new ColumnConstraints();
            column.setPercentWidth(percent);
            cards.getColumnConstraints().add(column);
        }
        GridPane.setConstraints(cards.getChildren().get(0), 0, 0);
        GridPane.setConstraints(cards.getChildren().get(1), stacked ? 0 : 1, stacked ? 1 : 0);
    }

    /** @param open whether the panel is open. While it is closing, Tab must already pass it by. */
    void connect(BooleanProperty open) {
        this.open = open;
        open.addListener((property, was, now) -> refresh());
        reachableWhileOpen(analyticsTabs);
        for (Button button : List.of(vehiclesPrevious, vehiclesNext, eventsPrevious, eventsNext))
            button.focusTraversableProperty().bind(open);
        for (ScrollPane scroll : scrolls.values())
            scroll.focusTraversableProperty().bind(open.and(DashboardController.overflowing(scroll)));
    }

    private void reachableWhileOpen(Pane buttons) {
        for (Node button : buttons.getChildren()) button.focusTraversableProperty().bind(open);
    }

    private void choose(View chosen) {
        view = chosen;
        scrolls.forEach((each, scroll) -> {
            scroll.setVisible(each == view);
            scroll.setManaged(each == view);
        });
        refresh();
    }

    /**
     * Call after every change of the playback, also for every frame.
     *
     * @param now the applied road's, or null while a demonstration is on screen
     */
    void show(DemoPlayback now) {
        boolean fromTheStart = now != playback || now != null && now.nanos() < lastNanos;
        playback = now;
        if (now == null) return;
        lastNanos = now.nanos();
        if (fromTheStart) {
            vehiclePages.reset();
            eventPages.reset();
        }
        boolean current = now.state() == State.PLAYING && !fromTheStart
                && now.nanos() / CADENCE_NANOS == shownTick && now.cycleIndex() == shownCycle;
        if (!current) refresh();
    }

    private void refresh() {
        if (playback == null || !open.get()) return;
        shownTick = playback.nanos() / CADENCE_NANOS;
        shownCycle = playback.cycleIndex();
        TrafficAnalytics analytics = playback.analytics().orElseThrow();
        PlanExplanation explanation = playback.explanation().orElseThrow();
        analyticsTime.setText("Cycle " + (shownCycle + 1) + ", up to " + decimal(analytics.seconds(), 2) + " s");
        switch (view) {
            case OVERVIEW -> showOverview(analytics, explanation);
            case PERFORMANCE -> showPerformance(analytics);
            case ALGORITHM -> showAlgorithm(explanation);
            case VEHICLES -> showVehicles();
            case EVENTS -> showEvents();
        }
    }

    private void showOverview(TrafficAnalytics analytics, PlanExplanation explanation) {
        List<PlanExplanation.Phase> planned = explanation.phases();
        while (greens.size() < planned.size()) addGreenRow();
        greenUnit.setText("of " + seconds(explanation.greenBudget()));
        for (int i = 0; i < greens.size(); i++) {
            GreenRow row = greens.get(i);
            boolean used = i < planned.size();
            row.box().setVisible(used);
            row.box().setManaged(used);
            if (!used) continue;
            double green = planned.get(i).interval().greenSeconds();
            row.name().setText(planned.get(i).interval().label());
            row.part().set(green / explanation.greenBudget());
            row.value().setText(seconds(green));
        }

        throughputLabel.setText(AnalyticsText.throughput(analytics.throughputPerHour()));
        List<List<String>> rows = new ArrayList<>();
        rows.add(AnalyticsText.traffic("All", analytics.all()));
        analytics.approaches().forEach((approach, totals) ->
                rows.add(AnalyticsText.traffic(RoadNames.of(approach), totals)));
        traffic.show(rows);
    }

    private void addGreenRow() {
        var name = new Label();
        name.getStyleClass().add("green-name");
        var bar = new Region();
        bar.getStyleClass().add("green-bar");
        var track = new StackPane(bar);
        track.getStyleClass().add("green-track");
        HBox.setHgrow(track, Priority.ALWAYS);
        var part = new SimpleDoubleProperty();
        bar.maxWidthProperty().bind(track.widthProperty().multiply(part));
        var value = new Label();
        value.getStyleClass().add("green-value");
        var box = new HBox(name, track, value);
        box.getStyleClass().add("green-row");
        greenRows.getChildren().add(box);
        greens.add(new GreenRow(box, name, part, value));
    }

    private void showPerformance(TrafficAnalytics analytics) {
        TrafficTotals all = analytics.all();
        TripSample sample = analytics.sample();
        times.show(AnalyticsText.times(all));
        timeNote.setText("Per vehicle: all " + count(all.generated()) + " generated, also unfinished ones so far. "
                + "Outside, slow and moving do not overlap. The starting queue stands from the start, which is "
                + "not a stop.");
        trips.show(List.of(
                List.of("Travel time", seconds(all.meanTravelSeconds()), seconds(sample.travelP50()),
                        seconds(sample.travelP95())),
                List.of("Delay", seconds(all.meanDelaySeconds()), seconds(sample.delayP50()),
                        seconds(sample.delayP95()))));
        tripNote.setText(AnalyticsText.sample(sample, all.completed()));
        delayNote.setText("Delay is the time on top of what the same vehicle needs on the same path alone and without "
                + "signals. " + count(all.unfinished()) + " unfinished vehicles are not included.");
    }

    private void showAlgorithm(PlanExplanation explanation) {
        List<String> labels = explanation.phases().stream().map(each -> each.interval().label()).toList();
        if (!labels.equals(phaseLabels)) {
            phaseLabels = labels;
            if (phase >= labels.size()) phase = 0;
            phaseChoice.getChildren().clear();
            phases = new ChoiceButtons<>(phaseChoice, "explain", IntStream.range(0, labels.size()).boxed().toList(),
                    labels::get, index -> "Explain " + labels.get(index), index -> {
                        phase = index;
                        refresh();
                    });
            reachableWhileOpen(phaseChoice);
        }
        phases.select(phase);

        PlanExplanation.Phase chosen = explanation.phases().get(phase);
        planBasis.setText(AnalyticsText.basis(explanation));
        lanes.show(chosen.lanes().stream().map(AnalyticsText::lane).toList());
        scores.show(AnalyticsText.scorePath(explanation, chosen));
        roundNote.setText(AnalyticsText.bounds(explanation));
        List<Round> all = explanation.allocation().rounds();
        rounds.show(IntStream.range(0, all.size()).mapToObj(i ->
                AnalyticsText.round(i + 1, all.get(i).remaining(), all.get(i).shares().get(phase))).toList());
    }

    private void showVehicles() {
        int total = playback.unfinished(0, 0).total();
        UnfinishedPage page = playback.unfinished(vehiclePages.show(total), Pager.SIZE);
        vehicles.show(page.trips().stream().map(AnalyticsText::vehicle).toList());

        List<LaneCoverage> coverage = playback.coverage();
        boolean adaptive = playback.adaptivePlan().isPresent();
        sensorNote.setText(coverage.isEmpty() ? "A single cycle takes no speed samples."
                : "One sample per second and lane so far. " + (adaptive
                        ? "The next plan uses them." : "The fixed plan does not use them."));
        sensorTable.setVisible(!coverage.isEmpty());
        sensorTable.setManaged(!coverage.isEmpty());
        sensors.show(coverage.stream().map(AnalyticsController::coverage).toList());
    }

    private static List<String> coverage(LaneCoverage lane) {
        SpeedSummary speed = lane.speed();
        return List.of(lane.lane().label(),
                speed.speed().isPresent() ? decimal(speed.speed().getAsDouble(), 1) : NONE,
                speed.validSamples() + " of " + speed.expectedSamples(), count(speed.emptySamples()),
                count(speed.dropouts()), count(speed.vehicleObservations()));
    }

    private void showEvents() {
        List<RunEvent> newestFirst = playback.events().reversed();
        int from = eventPages.show(newestFirst.size());
        events.show(newestFirst.stream().skip(from).limit(Pager.SIZE).map(AnalyticsText::event).toList());

        Optional<CompletedCycle> before = playback.previousCycle();
        cycles.show(List.of(
                List.of("Planned", decimal(playback.plan().cycleSeconds(), 2),
                        before.map(cycle -> decimal(cycle.plannedSeconds(), 2)).orElse(NONE)),
                List.of("Passed", decimal(playback.cycleSeconds(), 2),
                        before.map(cycle -> decimal(cycle.realizedSeconds(), 2)).orElse(NONE)),
                List.of("Overrun", decimal(playback.overrunSeconds(), 2),
                        before.map(cycle -> decimal(Math.max(0, cycle.realizedSeconds() - cycle.plannedSeconds()), 2))
                                .orElse(NONE))));
    }
}
