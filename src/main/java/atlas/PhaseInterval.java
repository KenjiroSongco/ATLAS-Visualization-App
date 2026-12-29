package atlas;

/** One phase's place in a cycle. Times are unrounded seconds from the start of the cycle. */
public record PhaseInterval(String label, double score, double greenSeconds,
                            double greenStart, double greenEnd, double clearanceEnd) {}
