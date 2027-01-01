package atlas.ui;

import atlas.Allocator.Share;
import atlas.ScoringConfig;
import atlas.road.Movement;
import atlas.simulation.AdaptivePlan;
import atlas.simulation.PlanExplanation;
import atlas.simulation.RoadNames;
import atlas.simulation.RunEvent;
import atlas.simulation.TrafficTotals;
import atlas.simulation.TripSample;
import atlas.simulation.VehicleTrip;
import atlas.simulation.VehicleType;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;

/** Puts the numbers of Analytics Studio into words. Uses no JavaFX classes. */
final class AnalyticsText {
    /** For whatever is not known or not used. */
    static final String NONE = "—";

    private AnalyticsText() {}

    static String count(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** Never "-0.0", which a delay of less than one simulation step below zero would give. */
    static String decimal(double value, int digits) {
        String text = String.format(Locale.ROOT, "%,." + digits + "f", value);
        return text.matches("-[0.]+") ? text.substring(1) : text;
    }

    static String seconds(double value) {
        return decimal(value, 1) + " s";
    }

    static String seconds(OptionalDouble value) {
        return value.isPresent() ? seconds(value.getAsDouble()) : NONE;
    }

    private static String perVehicle(double total, TrafficTotals totals, String unit) {
        return totals.generated() == 0 ? NONE : decimal(total / totals.generated(), 1) + unit;
    }

    // Overview

    static List<String> traffic(String name, TrafficTotals totals) {
        return List.of(name, count(totals.generated()), count(totals.waitingOutside()), count(totals.onRoad()),
                count(totals.completed()), count(totals.slowNow()), count(totals.queuedNow()));
    }

    static String throughput(OptionalDouble perHour) {
        return "Throughput " + (perHour.isPresent() ? decimal(perHour.getAsDouble(), 0) : NONE) + " vehicles/h";
    }

    // Performance

    static List<List<String>> times(TrafficTotals totals) {
        return List.of(
                List.of("Waiting outside", seconds(totals.externalWaitSeconds()),
                        seconds(totals.meanExternalWaitSeconds())),
                time("Slow on road, up to 5 km/h", totals.slowSeconds(), totals),
                time("   of which standing still", totals.stoppedSeconds(), totals),
                time("Moving on road", totals.movingSeconds(), totals),
                List.of("Stops on road", count(totals.stops()), perVehicle(totals.stops(), totals, "")));
    }

    private static List<String> time(String name, double total, TrafficTotals totals) {
        return List.of(name, seconds(total), perVehicle(total, totals, " s"));
    }

    /** Which trips each number stands for. */
    static String sample(TripSample sample, long completed) {
        if (completed == 0) return "No vehicle has completed its trip yet.";
        String limit = " P50 and P95 use at most the latest " + count(TripSample.MOST_TRIPS) + ".";
        return sample.wholeRun() ? "All values: " + count(completed) + " completed trips." + limit
                : "Mean: " + count(completed) + " completed trips. P50 and P95: only the latest "
                        + count(sample.trips()) + ".";
    }

    // Algorithm

    /** What the scores of all phases are based on. */
    static String basis(PlanExplanation explanation) {
        if (explanation.mode().isEmpty())
            return "Planned once from the starting queue. Each vehicle the phase could release counts 1. "
                    + "Speeds and D03 are not used.";
        return switch (explanation.mode().get()) {
            case SPEED_DEFICIT -> {
                ScoringConfig scoring = explanation.scoring().orElseThrow();
                yield "D03, experimental. Lane score = queue × weight. The weight rises from 1 at "
                        + StatusSidebarController.referenceSpeed(scoring) + " or more to "
                        + decimal(1 + scoring.alpha(), 2) + " at 0 km/h. Speeds are from the cycle before.";
            }
            case CONFIGURED_QUEUE_ONLY -> "Queues only, because the sensitivity is 0.";
            case QUEUE_ONLY_FALLBACK -> "Queue-only fallback for every lane: "
                    + String.join("; ", explanation.fallbackReasons()) + ".";
        };
    }

    static List<String> lane(PlanExplanation.Lane lane) {
        OptionalDouble speed = lane.speed().isPresent() ? lane.speed().get().speed() : OptionalDouble.empty();
        return List.of(RoadNames.of(lane.lane().approach()) + " lane " + (lane.lane().lane() + 1),
                count(lane.queue()),
                lane.queueOutside().isPresent() ? count(lane.queueOutside().getAsInt()) : NONE,
                speed.isPresent() ? decimal(speed.getAsDouble(), 1) : NONE,
                lane.weight().isPresent() ? decimal(lane.weight().getAsDouble(), 3) : NONE,
                decimal(lane.score(), 2));
    }

    static List<List<String>> scorePath(PlanExplanation explanation, PlanExplanation.Phase phase) {
        String score = decimal(phase.interval().score(), 2);
        List<String> green = List.of("Green for this phase", seconds(phase.interval().greenSeconds()));
        if (phase.highestLaneScore().isEmpty())
            return List.of(List.of("Phase score, sum of the lanes", score), green);
        double weight = AdaptivePlan.BUSIEST_LANE_WEIGHT;
        return List.of(
                List.of("Highest lane score, weight " + decimal(weight, 1),
                        decimal(phase.highestLaneScore().getAsDouble(), 2)),
                List.of("Mean lane score, weight " + decimal(1 - weight, 1),
                        decimal(phase.meanLaneScore().orElseThrow(), 2)),
                List.of("Phase score", score), green);
    }

    static String bounds(PlanExplanation explanation) {
        return seconds(explanation.greenBudget()) + " of green are shared by score. Each phase gets "
                + decimal(explanation.timing().min(), 0) + " to " + decimal(explanation.timing().max(), 0)
                + " s. Time that a bound adds or takes is shared again among the rest.";
    }

    static List<String> round(int number, double remaining, Share share) {
        return List.of(count(number), decimal(remaining, 1),
                share.settledBefore() ? NONE : decimal(share.proportional(), 1), decimal(share.green(), 1),
                outcome(share));
    }

    static String outcome(Share share) {
        if (share.settledBefore()) return "Settled before";
        return switch (share.bound()) {
            case NONE -> share.settled() ? "Final" : "Shared again";
            case MINIMUM -> share.settled() ? "Raised to minimum" : "Below minimum, shared again";
            case MAXIMUM -> share.settled() ? "Cut to maximum" : "Above maximum, shared again";
        };
    }

    // Vehicles

    static List<String> vehicle(VehicleTrip trip) {
        return List.of(String.valueOf(trip.id()), RoadNames.of(new Movement(trip.approach(), trip.turn())),
                one(trip.type()), trip.waitingOutside() ? "Outside" : "On road",
                decimal(trip.externalWaitSeconds(), 1), decimal(trip.slowSeconds(), 1),
                decimal(trip.stoppedSeconds(), 1), decimal(trip.movingSeconds(), 1), count(trip.stops()));
    }

    /** What a single vehicle of a type is called, such as "Modern jeepney". */
    static String one(VehicleType type) {
        return switch (type) {
            case SUV -> "SUV";
            case UV_EXPRESS -> "UV Express";
            default -> type.name().charAt(0) + type.name().substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
        };
    }

    // Events

    static List<String> event(RunEvent event) {
        return List.of(switch (event.kind()) {
            case CYCLE -> "Cycle";
            case FALLBACK -> "Fallback";
            case CLEARANCE_OVERRUN -> "Clearance overrun";
        }, count(event.cycle() + 1), event.phase().orElse(NONE), decimal(event.startSeconds(), 2),
                decimal(event.durationSeconds(), 2), details(event));
    }

    private static String details(RunEvent event) {
        String details = switch (event.kind()) {
            case CYCLE -> event.ongoing() ? "" : "Finished.";
            case FALLBACK -> "Scored from queues only: " + String.join("; ", event.reasons()) + ".";
            case CLEARANCE_OVERRUN -> "All red was held until the junction was clear.";
        };
        return event.ongoing() ? ("In progress. " + details).strip() : details;
    }
}
