package atlas.evaluation;

import atlas.evaluation.EvaluationBatch.Controller;
import atlas.evaluation.EvaluationBatch.Scenario;
import atlas.simulation.EvaluationCase;
import atlas.simulation.EvaluationResult;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/** Compares signal controllers on the same traffic, without a window. Needs a batch file and a new folder. */
public final class EvaluationMain {
    static final int DONE = 0;
    static final int FAILED = 1;
    static final int WRONG_INPUT = 2;

    private EvaluationMain() {}

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    /** Returns the exit code. */
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length != 2) {
            err.println("Usage: atlas.evaluation.EvaluationMain <batch.json> <new output folder>");
            return WRONG_INPUT;
        }
        try {
            byte[] source = BatchReader.load(Path.of(args[0]));
            EvaluationBatch batch = BatchReader.parse(source);
            Path folder = Path.of(args[1]);
            try (BatchExport export = new BatchExport(folder, source)) {
                run(batch, export, out);
                export.finish();
            }
            out.println("The results are in " + folder.toAbsolutePath());
            return DONE;
        } catch (BatchException | InvalidPathException wrong) {
            err.println("Cannot run the evaluation. " + wrong.getMessage());
            return WRONG_INPUT;
        } catch (IOException failure) {
            err.println("The evaluation failed: " + failure);
            return FAILED;
        }
    }

    /** Only the run with fixed signals is kept, and only for the scenario and seed that it belongs to. */
    private static void run(EvaluationBatch batch, BatchExport export, PrintStream out) throws IOException {
        Pools pools = new Pools(batch.controllers().getFirst().id());
        int done = 0;
        for (Scenario scenario : batch.scenarios())
            for (int seed : batch.seeds()) {
                var input = new EvaluationCase(EvaluationBatch.roadScenario(scenario, seed),
                        batch.observationSeconds(), batch.deadlineSeconds());
                export.inputs(scenario.name(), seed, input.arrivals());
                EvaluationResult fixed = null;
                for (Controller controller : batch.controllers()) {
                    EvaluationResult result = input.run(controller.policy());
                    if (fixed == null) fixed = result;
                    Reduction reduction = export.run(scenario.name(), seed, controller, result, fixed);
                    pools.add(scenario.name(), controller.id(), BatchExport.waits(result), reduction);
                    done++;
                }
                out.println(scenario.name() + ", seed " + seed + ": " + done + " of " + batch.runs() + " runs done");
            }
        export.pooled(batch.controllers(), pools.pools());
    }
}
