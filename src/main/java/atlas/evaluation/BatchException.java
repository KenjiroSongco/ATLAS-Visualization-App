package atlas.evaluation;

/** Something that the user has to change before a batch can run. The message says what, in one line. */
final class BatchException extends Exception {
    private static final long serialVersionUID = 1;

    /** @param message may quote the input, so whatever could confuse a terminal is taken out */
    BatchException(String message) {
        super(message.replaceAll("[\\p{Cc}\\p{Cf}]", "?"));
    }
}
