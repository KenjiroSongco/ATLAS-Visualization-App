package atlas.simulation;

/** A way of sharing the cycle between the movements of a road. */
public enum PhaseScheme {
    SEQUENTIAL("One arm at a time",
            "Each arm has a phase for all of its traffic."),
    PROTECTED_LEFTS("Opposing arms, separate lefts",
            "Opposing arms go straight on and right together. Their left turns have a phase of their own."),
    OPPOSING("Opposing arms if compatible",
            "Opposing arms share a phase if none of their paths conflict. Otherwise each arm has its own."),
    CUSTOM("Custom phases",
            "Choose the number of phases and one phase for every movement.");

    private final String title;
    private final String description;

    PhaseScheme(String title, String description) {
        this.title = title;
        this.description = description;
    }

    /** For display. */
    public String title() {
        return title;
    }

    /** What it does, for display. */
    public String description() {
        return description;
    }
}
