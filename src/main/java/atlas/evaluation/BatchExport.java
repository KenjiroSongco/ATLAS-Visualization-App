package atlas.evaluation;

import atlas.evaluation.EvaluationBatch.Controller;
import atlas.evaluation.Pools.Pool;
import atlas.road.Approach;
import atlas.simulation.ControlPolicy;
import atlas.simulation.EvaluatedCycle;
import atlas.simulation.EvaluationCase.Arrival;
import atlas.simulation.EvaluationResult;
import atlas.simulation.VehicleTrip;
import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Writes the results of a batch into a folder of its own, run by run, so that they need not be kept. The same
 * batch always gives the same files. Until everything has been written, a file in the folder says so.
 */
final class BatchExport implements Closeable {
    static final String BATCH = "batch.json";
    static final String INPUTS = "inputs.csv";
    static final String TRIPS = "trips.csv";
    static final String RUNS = "runs.csv";
    static final String APPROACHES = "approaches.csv";
    static final String CYCLES = "cycles.csv";
    static final String POOLED = "pooled.csv";
    static final String UNFINISHED = "INCOMPLETE.txt";

    private static final List<String> RUN_KEY = List.of("scenario", "seed", "controller");
    private static final List<String> SETTINGS = List.of("method", "alpha", "speed_loss_percent");
    private static final List<String> WAITS = List.of("generated", "completed", "outside", "on_road", "run_complete",
            "total_wait_seconds", "mean_wait_seconds", "max_wait_seconds", "mean_external_wait_seconds",
            "max_external_wait_seconds", "mean_slow_seconds", "max_slow_seconds", "reduction_percent",
            "reduction_status");

    private final Path folder;
    private final List<CsvFile> files = new ArrayList<>();
    private final CsvFile inputs;
    private final CsvFile trips;
    private final CsvFile runs;
    private final CsvFile approaches;
    private final CsvFile cycles;
    private final CsvFile pooled;

    /**
     * @param batch the batch file, which is copied
     * @throws BatchException if the folder is not new or empty
     */
    BatchExport(Path folder, byte[] batch) throws IOException, BatchException {
        this.folder = folder;
        requireUnused(folder);
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(UNFINISHED),
                "The evaluation is still running or has failed. Do not use these results.\n",
                StandardOpenOption.CREATE_NEW);
        Files.write(folder.resolve(BATCH), batch, StandardOpenOption.CREATE_NEW);
        try {
            inputs = file(INPUTS, List.of("scenario", "seed", "vehicle_id", "approach", "turn", "inbound_lane",
                    "outbound_lane", "vehicle_type", "arrival_seconds", "starting_queue", "top_speed_mps",
                    "acceleration_mps2", "variant", "extra_gap_metres"));
            trips = file(TRIPS, RUN_KEY, List.of("vehicle_id", "approach", "status", "arrival_seconds",
                    "admitted_seconds", "exit_seconds", "external_wait_seconds", "slow_seconds", "wait_seconds",
                    "stopped_seconds", "moving_seconds", "stops", "unimpeded_seconds"));
            runs = file(RUNS, RUN_KEY, SETTINGS, WAITS, List.of("end_seconds", "cycles", "fallback_cycles",
                    "fallback_rate", "cycles_after_first", "fallback_cycles_after_first",
                    "fallback_rate_after_first"));
            approaches = file(APPROACHES, RUN_KEY, List.of("phase", "approach"), WAITS, List.of("green_changes",
                    "mean_abs_green_change_seconds", "max_abs_green_change_seconds", "direction_pairs",
                    "green_reversals", "green_reversal_rate"));
            cycles = file(CYCLES, RUN_KEY, List.of("cycle", "start_seconds", "elapsed_seconds", "cycle_complete",
                    "phase", "approach", "green_seconds", "green_change_seconds", "clearance_hold_seconds",
                    "fallback", "fallback_reasons"));
            pooled = file(POOLED, List.of("scenario", "controller"), SETTINGS, List.of("runs"), WAITS);
        } catch (IOException | RuntimeException failure) {
            try {
                close();
            } catch (IOException another) {
                failure.addSuppressed(another);
            }
            throw failure;
        }
    }

    /** Nothing is ever overwritten or mixed with other results. */
    private static void requireUnused(Path folder) throws IOException, BatchException {
        if (!Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) return;
        if (!Files.isDirectory(folder)) throw new BatchException(folder + " is not a folder");
        try (Stream<Path> entries = Files.list(folder)) {
            if (entries.findAny().isPresent())
                throw new BatchException(folder + " is not empty. Nothing is overwritten, so choose a new folder");
        }
    }

    @SafeVarargs
    private CsvFile file(String name, List<String>... header) throws IOException {
        CsvFile file = new CsvFile(folder.resolve(name), Stream.of(header).flatMap(List::stream).toList());
        files.add(file);
        return file;
    }

    /** What all runs of one scenario and seed have in common. */
    void inputs(String scenario, int seed, List<Arrival> arrivals) throws IOException {
        for (Arrival arrival : arrivals)
            inputs.row(scenario, seed, arrival.id(), arrival.approach(), arrival.turn(), arrival.inboundLane() + 1,
                    arrival.outboundLane() + 1, arrival.type(), arrival.arrivalSeconds(),
                    arrival.arrivalSeconds() == 0, arrival.topSpeed(), arrival.acceleration(), arrival.variant(),
                    arrival.extraGapMetres());
    }

    /** One run, compared with the one that had fixed signals. Returns the comparison of all vehicles. */
    Reduction run(String scenario, int seed, Controller controller, EvaluationResult result, EvaluationResult fixed)
            throws IOException {
        List<Object> key = List.of(scenario, seed, controller.id());
        boolean matched = Reduction.matched(fixed.trips(), result.trips());
        WaitSummary waits = waits(result);
        Reduction reduction = result == fixed ? Reduction.BASELINE
                : Reduction.between(waits(fixed), waits, matched);
        Fallbacks all = Fallbacks.of(result.cycles());
        Fallbacks later = Fallbacks.afterTheFirst(result.cycles());
        runs.row(key, settings(controller.policy()), columns(waits, reduction), result.endSeconds(), all.cycles(),
                all.fallbacks(), all.rate(), later.cycles(), later.fallbacks(), later.rate());

        // In a batch, every approach has a phase of its own, in the same order.
        for (Approach approach : Approach.values()) {
            WaitSummary arm = waits(result, approach);
            GreenChanges changes = GreenChanges.of(result.cycles().stream()
                    .mapToDouble(cycle -> green(cycle, approach)).toArray());
            approaches.row(key, approach.ordinal() + 1, approach, columns(arm, result == fixed ? Reduction.BASELINE
                            : Reduction.between(waits(fixed, approach), arm, matched)),
                    changes.changes(), changes.meanAbsolute(), changes.maxAbsolute(), changes.directionPairs(),
                    changes.reversals(), changes.reversalRate());
        }
        writeCycles(key, result.cycles());
        for (VehicleTrip trip : result.trips())
            trips.row(key, trip.id(), trip.approach(), status(trip), trip.arrivalSeconds(), trip.admittedSeconds(),
                    trip.exitSeconds(), trip.externalWaitSeconds(), trip.slowSeconds(), WaitSummary.wait(trip),
                    trip.stoppedSeconds(), trip.movingSeconds(), trip.stops(), trip.unimpededSeconds());
        return reduction;
    }

    private void writeCycles(List<Object> key, List<EvaluatedCycle> played) throws IOException {
        for (int i = 0; i < played.size(); i++) {
            EvaluatedCycle cycle = played.get(i);
            for (Approach approach : Approach.values())
                cycles.row(key, cycle.index() + 1, cycle.startSeconds(), cycle.elapsedSeconds(), cycle.complete(),
                        approach.ordinal() + 1, approach, green(cycle, approach),
                        i == 0 ? null : GreenChanges.change(green(played.get(i - 1), approach),
                                green(cycle, approach)),
                        cycle.overruns().get(approach.ordinal()), !cycle.fallbackReasons().isEmpty(),
                        String.join("; ", cycle.fallbackReasons()));
        }
    }

    void pooled(List<Controller> controllers, List<Pool> pools) throws IOException {
        for (Pool pool : pools) {
            ControlPolicy policy = controllers.stream().filter(known -> known.id().equals(pool.controller()))
                    .findFirst().orElseThrow().policy();
            pooled.row(pool.scenario(), pool.controller(), settings(policy), pool.runs(),
                    columns(pool.waits(), pool.reduction()));
        }
    }

    static WaitSummary waits(EvaluationResult result) {
        return WaitSummary.of(result.trips(), result.complete());
    }

    private static WaitSummary waits(EvaluationResult result, Approach approach) {
        return WaitSummary.of(result.trips().stream().filter(trip -> trip.approach() == approach).toList(),
                result.complete());
    }

    private static double green(EvaluatedCycle cycle, Approach approach) {
        return cycle.plan().intervals().get(approach.ordinal()).greenSeconds();
    }

    private static String status(VehicleTrip trip) {
        return trip.finished() ? "completed" : trip.waitingOutside() ? "outside" : "on_road";
    }

    private static List<Object> settings(ControlPolicy policy) {
        return List.of(policy.method(), policy.alpha(), policy.speedLossPercent());
    }

    private static List<Object> columns(WaitSummary waits, Reduction reduction) {
        return List.of(waits.generated(), waits.completed(), waits.outside(), waits.onRoad(), waits.runComplete(),
                waits.totalWait(), waits.meanWait(), waits.maxWait(), waits.meanExternal(), waits.maxExternal(),
                waits.meanSlow(), waits.maxSlow(), reduction.percent(), reduction.status());
    }

    /** To be called once everything has been written. */
    void finish() throws IOException {
        close();
        Files.delete(folder.resolve(UNFINISHED));
    }

    @Override public void close() throws IOException {
        IOException failure = null;
        for (CsvFile file : files)
            try {
                file.close();
            } catch (IOException another) {
                if (failure == null) failure = another;
                else failure.addSuppressed(another);
            }
        files.clear();
        if (failure != null) throw failure;
    }
}
