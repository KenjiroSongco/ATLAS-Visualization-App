package atlas.cli;

import atlas.TimingConfig;
import java.io.PrintStream;
import java.util.Collection;
import java.util.OptionalDouble;
import java.util.Scanner;
import java.util.function.Function;

/** Console prompts that repeat until the answer for that one field is valid. */
final class InputHandler {
    static final String CANCEL = "/cancel";

    /** The user abandoned the current scenario. */
    static final class Cancelled extends RuntimeException {}

    /** There is no more input to read. */
    static final class EndOfInput extends RuntimeException {}

    private final Scanner scanner;
    private final PrintStream out;

    InputHandler(Scanner scanner, PrintStream out) {
        this.scanner = scanner;
        this.out = out;
    }

    int menuChoice(int options) {
        while (true) {
            out.print("Choose 1-" + options + ": ");
            Integer choice = parseInt(line());
            if (choice != null && choice >= 1 && choice <= options) return choice;
            out.println("Please choose 1-" + options + ".");
        }
    }

    int phaseCount(TimingConfig timing) {
        return ask("Number of phases: ", text -> {
            Integer count = parseInt(text);
            if (count == null) throw new IllegalArgumentException("Please enter a whole number.");
            try {
                timing.budget(count);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(phaseRangeMessage(timing));
            }
            return count;
        });
    }

    /** Words the limits TimingConfig.budget enforces, using the same 1e-9 s tolerance. */
    private static String phaseRangeMessage(TimingConfig timing) {
        // A zero divisor gives Infinity, which the cast saturates to Long.MAX_VALUE.
        long fewest = Math.max(1,
                (long) Math.ceil((timing.cycle() - 1e-9) / (timing.clearance() + timing.max())));
        long most = (long) Math.floor(
                (timing.cycle() + 1e-9) / (timing.clearance() + timing.min()));
        if (fewest > most) return "No phase count is feasible with this timing configuration.";
        String range = most == Long.MAX_VALUE ? "of at least " + fewest
                : fewest == most ? "of exactly " + fewest
                : "from " + fewest + " to " + most;
        return "Please enter a number of phases " + range + ".";
    }

    String label(String defaultLabel, Collection<String> used) {
        return ask("Label [" + defaultLabel + "]: ", text -> {
            String label = text.isEmpty() ? defaultLabel : text;
            if (used.stream().anyMatch(label::equalsIgnoreCase)) {
                throw new IllegalArgumentException(
                        "Label \"" + label + "\" is already used. Enter a different one.");
            }
            return label;
        });
    }

    int nonNegativeInt(String prompt) {
        return ask(prompt, text -> {
            Integer value = parseInt(text);
            if (value == null || value < 0) {
                throw new IllegalArgumentException("Please enter a whole number, zero or greater.");
            }
            return value;
        });
    }

    double nonNegativeDouble(String prompt) {
        return ask(prompt, text -> parseNonNegative(text,
                "Please enter a finite number, zero or greater."));
    }

    /** A blank answer means the value is unavailable; anything else must be valid. */
    OptionalDouble optionalNonNegativeDouble(String prompt) {
        return ask(prompt, text -> text.isEmpty() ? OptionalDouble.empty()
                : OptionalDouble.of(parseNonNegative(text,
                        "Please enter a finite number, zero or greater, or leave blank.")));
    }

    private static double parseNonNegative(String text, String message) {
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            value = Double.NaN;
        }
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException(message);
        return value + 0.0; // turns -0.0 into 0.0
    }

    /** Prompts inside a scenario, where /cancel is accepted. */
    private <T> T ask(String prompt, Function<String, T> parse) {
        while (true) {
            out.print(prompt);
            String text = line();
            if (text.equalsIgnoreCase(CANCEL)) throw new Cancelled();
            try {
                return parse.apply(text);
            } catch (IllegalArgumentException e) {
                out.println(e.getMessage());
            }
        }
    }

    private String line() {
        if (!scanner.hasNextLine()) throw new EndOfInput();
        return scanner.nextLine().strip();
    }

    private static Integer parseInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
