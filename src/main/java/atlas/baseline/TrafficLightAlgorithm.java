package atlas.baseline;

import atlas.Allocator;
import atlas.ScoredPhase;
import atlas.TimingConfig;
import java.util.ArrayList;
import java.util.List;

/**
 * Original ATLAS formula (queue weight 0.8, reference speed 40), kept as a historical comparison
 * baseline. The CLI scores traffic with atlas.SpeedDeficitScorer (D03) instead.
 */
public class TrafficLightAlgorithm {
    private static final double REFERENCE_SPEED = 40.0;
    private static final double QUEUE_WEIGHT = 0.8;

    public double[] calculateGreenTimes(Phase[] phases) {
        return Allocator.allocate(score(phases), TimingConfig.DEFAULT);
    }

    public List<ScoredPhase> score(Phase[] phases) {
        if (phases == null) throw new IllegalArgumentException("Missing phases");
        List<ScoredPhase> inputs = new ArrayList<>(phases.length);
        for (Phase phase : phases) {
            if (phase == null || phase.getQueueLength() < 0 ||
                !Double.isFinite(phase.getAverageSpeed()) || phase.getAverageSpeed() < 0) {
                throw new IllegalArgumentException("Invalid traffic observation");
            }
            inputs.add(new ScoredPhase(phase.getName(),
                    phase.calculatePriorityScore(REFERENCE_SPEED, QUEUE_WEIGHT)));
        }
        return inputs;
    }
}
