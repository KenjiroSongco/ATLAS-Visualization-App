package legacy;

// M1 test double. Deliberately bypasses the unresolved traffic model (D03).
final class Phase {
    private final double score;

    Phase(double score) {
        this.score = score;
    }

    double calculatePriorityScore(double optimalSpeed, double alpha) {
        return score;
    }
}
