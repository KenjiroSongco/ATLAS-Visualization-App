package atlas;

import static org.junit.jupiter.api.Assertions.*;

import atlas.Allocator.Bound;
import atlas.Allocator.Round;
import atlas.Allocator.Share;
import atlas.Allocator.Trace;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** M5.8-A02: the steps of an allocation, against rounds worked out by hand. */
class AllocationTraceTest {
    private static List<ScoredPhase> phases(double... scores) {
        List<ScoredPhase> phases = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) phases.add(new ScoredPhase("P" + i, scores[i]));
        return phases;
    }

    private static Trace trace(double... scores) {
        return Allocator.trace(phases(scores), TimingConfig.DEFAULT);
    }

    private static void assertShare(Share share, double proportional, double green, Bound bound,
            boolean settledBefore, boolean settled) {
        assertEquals(proportional, share.proportional(), 1e-9);
        assertEquals(green, share.green(), 1e-9);
        assertEquals(bound, share.bound());
        assertEquals(settledBefore, share.settledBefore());
        assertEquals(settled, share.settled());
    }

    @Test void sharesWithinTheBoundsNeedOneRound() {
        Trace trace = trace(35, 25, 20, 20);
        assertEquals(100, trace.budget());
        assertEquals(1, trace.rounds().size());
        Round only = trace.rounds().getFirst();
        assertEquals(100, only.remaining());
        assertEquals(0, only.deficit());
        assertEquals(0, only.excess());
        double[] expected = {35, 25, 20, 20};
        for (int i = 0; i < 4; i++)
            assertShare(only.shares().get(i), expected[i], expected[i], Bound.NONE, false, true);
    }

    @Test void timeForTheMinimumIsTakenFromTheOthersRoundByRound() {
        Trace trace = trace(20, 5, 5, 0);
        assertEquals(3, trace.rounds().size());

        Round first = trace.rounds().get(0);
        assertEquals(15, first.deficit(), 1e-9);
        assertShare(first.shares().get(0), 200.0 / 3, 200.0 / 3, Bound.NONE, false, false);
        assertShare(first.shares().get(1), 50.0 / 3, 50.0 / 3, Bound.NONE, false, false);
        assertShare(first.shares().get(3), 0, 15, Bound.MINIMUM, false, true);

        Round second = trace.rounds().get(1);
        assertEquals(85, second.remaining(), 1e-9);
        assertShare(second.shares().get(0), 170.0 / 3, 170.0 / 3, Bound.NONE, false, false);
        assertShare(second.shares().get(1), 85.0 / 6, 15, Bound.MINIMUM, false, true);
        assertShare(second.shares().get(3), 15, 15, Bound.MINIMUM, true, true);

        Round third = trace.rounds().get(2);
        assertEquals(55, third.remaining(), 1e-9);
        assertShare(third.shares().get(0), 55, 55, Bound.NONE, false, true);
        assertShare(third.shares().get(2), 15, 15, Bound.MINIMUM, true, true);
        assertEquals(List.of(55.0, 15.0, 15.0, 15.0), trace.greens());
    }

    @Test void timeBeyondTheMaximumGoesToTheOthers() {
        Trace trace = trace(9, 1);
        assertEquals(110, trace.budget());
        assertEquals(2, trace.rounds().size());
        Round first = trace.rounds().getFirst();
        assertEquals(4, first.deficit(), 1e-9);
        assertEquals(19, first.excess(), 1e-9);
        assertShare(first.shares().get(0), 99, 80, Bound.MAXIMUM, false, true);
        assertShare(first.shares().get(1), 11, 15, Bound.MINIMUM, false, false); // only for this round
        Round last = trace.rounds().getLast();
        assertEquals(30, last.remaining(), 1e-9);
        assertShare(last.shares().get(0), 80, 80, Bound.MAXIMUM, true, true);
        assertShare(last.shares().get(1), 30, 30, Bound.NONE, false, true);
    }

    @Test void withoutAnyScoreTheTimeIsSharedEvenly() {
        Trace trace = trace(0, 0, 0, 0);
        assertEquals(1, trace.rounds().size());
        assertEquals(List.of(25.0, 25.0, 25.0, 25.0), trace.greens());
    }

    @Test void theTraceAlwaysEndsWithTheAllocation() {
        Random random = new Random(58);
        for (int trial = 0; trial < 2000; trial++) {
            int count = 2 + random.nextInt(5);
            double[] scores = random.doubles(count, 0, 40).map(score -> score < 8 ? 0 : score).toArray();
            Trace trace = trace(scores);
            double[] greens = Allocator.allocate(phases(scores), TimingConfig.DEFAULT);
            assertArrayEquals(greens, trace.greens().stream().mapToDouble(Double::doubleValue).toArray(), 0);
            assertArrayEquals(greens,
                    trace.rounds().getLast().shares().stream().mapToDouble(Share::green).toArray(), 0);
            assertTrue(trace.rounds().getLast().shares().stream().allMatch(Share::settled));
            assertEquals(trace.budget(), Arrays.stream(greens).sum(), 1e-6);
        }
    }

    @Test void theSameInputIsRejectedAsByTheAllocation() {
        assertThrows(IllegalArgumentException.class, () -> Allocator.trace(null, TimingConfig.DEFAULT));
        assertThrows(IllegalArgumentException.class, () -> trace(1));
    }
}
