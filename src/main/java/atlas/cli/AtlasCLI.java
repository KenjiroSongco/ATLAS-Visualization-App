package atlas.cli;

import atlas.CyclePlan;
import atlas.ScoredPhase;
import atlas.ScoringConfig;
import atlas.SpeedDeficitScorer;
import atlas.TimingConfig;
import atlas.TrafficObservation;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Scanner;

/** Interactive menu. Calculation lives in the simulation classes; text lives in ResultFormatter. */
public class AtlasCLI {
    private final InputHandler input;
    private final PrintStream out;
    private final TimingConfig timing;
    private final ScoringConfig scoring;

    AtlasCLI(Scanner scanner, PrintStream out, TimingConfig timing) {
        this(scanner, out, timing, ScoringConfig.DEFAULT);
    }

    AtlasCLI(Scanner scanner, PrintStream out, TimingConfig timing, ScoringConfig scoring) {
        this.scoring = scoring;
        this.input = new InputHandler(scanner, out);
        this.out = out;
        this.timing = timing;
    }

    public static void main(String[] args) {
        int status = new AtlasCLI(new Scanner(System.in), System.out, TimingConfig.DEFAULT).run();
        if (status != 0) System.exit(status);
    }

    /** Returns the process exit status: 1 if input ended part-way through a scenario. */
    int run() {
        out.println("ATLAS - Advancing Traffic Lights Algorithm System");
        while (true) {
            int choice;
            try {
                printMenu();
                choice = input.menuChoice(4);
            } catch (InputHandler.EndOfInput e) {
                out.printf("%nGoodbye.%n");
                return 0;
            }
            if (choice == 4) {
                out.println("Goodbye.");
                return 0;
            }
            if (choice == 3) {
                out.print(ResultFormatter.timing(timing));
                out.print(ResultFormatter.scoringSettings(scoring));
                continue;
            }
            try {
                simulate(choice == 1);
            } catch (InputHandler.Cancelled e) {
                out.println("Scenario cancelled.");
            } catch (InputHandler.EndOfInput e) {
                out.printf("%nInput ended during a simulation; scenario discarded.%n");
                return 1;
            }
        }
    }

    private void printMenu() {
        out.println();
        out.println("1. Simulate using traffic measurements");
        out.println("2. Simulate using explicit priority scores");
        out.println("3. View timing configuration");
        out.println("4. Exit");
    }

    private void simulate(boolean fromTraffic) {
        out.println("Type " + InputHandler.CANCEL + " at any prompt to return to the menu.");
        int count = input.phaseCount(timing);
        List<String> labels = new ArrayList<>(count);
        List<TrafficObservation> observations = new ArrayList<>(count);
        List<ScoredPhase> scored = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            out.printf("%nPhase %d of %d%n", i, count);
            String label = input.label("Phase " + i, labels);
            labels.add(label);
            if (fromTraffic) {
                int queue = input.nonNegativeInt("Queue length (waiting vehicles): ");
                OptionalDouble speed = input.optionalNonNegativeDouble(
                        "Previous-cycle average speed (km/h, blank if unavailable): ");
                observations.add(new TrafficObservation(label, queue, speed));
            } else {
                scored.add(new ScoredPhase(label, input.nonNegativeDouble("Priority score: ")));
            }
        }
        if (fromTraffic) {
            // Typed speeds are taken as measurements from the previous cycle.
            var result = SpeedDeficitScorer.score(observations, scoring, true);
            out.print(ResultFormatter.scoring(result, scoring));
            scored = result.phases();
        }
        out.print(ResultFormatter.results(CyclePlan.from(scored, timing)));
    }
}
