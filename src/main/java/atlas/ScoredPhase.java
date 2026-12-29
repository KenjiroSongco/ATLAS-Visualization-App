package atlas;

public record ScoredPhase(String label, double score) {
    public ScoredPhase {
        if (label == null || label.isBlank()) throw new IllegalArgumentException("Missing label");
        label = label.strip();
        if (!Double.isFinite(score) || score < 0)
            throw new IllegalArgumentException("Invalid score for " + label);
    }
}
