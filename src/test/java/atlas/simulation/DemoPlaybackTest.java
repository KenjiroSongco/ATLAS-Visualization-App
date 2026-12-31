package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.simulation.DemoPlayback.State;
import atlas.simulation.SignalStatus.Stage;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Time is passed in, so nothing here waits for a clock. */
class DemoPlaybackTest {
    private static final long SECOND = 1_000_000_000L;
    /** About 60 frames per second, and never a whole number of simulation steps. */
    private static final long FRAME = 16_666_667;

    private static DemoPlayback playing(int speed) {
        DemoPlayback playback = T12Demo.playback();
        while (playback.speed() != speed) playback.cycleSpeed();
        playback.play();
        return playback;
    }

    private static void assertSame(DemoPlayback expected, DemoPlayback actual, String what) {
        assertEquals(expected.nanos(), actual.nanos(), what);
        assertEquals(expected.state(), actual.state(), what);
        assertEquals(expected.signal(), actual.signal(), what);
        assertEquals(expected.vehicles(), actual.vehicles(), what);
    }

    @Test void startsPausedAtZeroOnTheFirstGreen() {
        DemoPlayback playback = T12Demo.playback();
        assertEquals(State.PAUSED, playback.state());
        assertEquals(0, playback.seconds());
        assertEquals(1, playback.speed());
        assertEquals(Stage.GREEN, playback.signal().stage());
        assertFalse(playback.vehicles().isEmpty());
    }

    @Test void timePassesOnlyWhilePlaying() {
        DemoPlayback playback = T12Demo.playback();
        List<Vehicle> start = playback.vehicles();
        playback.advance(SECOND);
        assertEquals(0, playback.nanos());
        assertEquals(start, playback.vehicles());

        playback.play();
        playback.advance(SECOND);
        playback.advance(0);
        playback.advance(-SECOND);
        assertEquals(1, playback.seconds());
        playback.pause();
        playback.advance(SECOND);
        assertEquals(1, playback.seconds());
        playback.play();
        playback.advance(SECOND / 2);
        assertEquals(1.5, playback.seconds());
    }

    @Test void theSpeedGoesFromOneToTwoToFourAndBack() {
        DemoPlayback playback = playing(1);
        for (int speed : new int[] {1, 2, 4, 1}) {
            assertEquals(speed, playback.speed());
            long before = playback.nanos();
            playback.advance(SECOND);
            assertEquals(before + speed * SECOND, playback.nanos());
            playback.cycleSpeed();
        }
        assertEquals(State.PLAYING, playback.state(), "changing the speed does not pause");
    }

    @Test void equalTimesLookTheSameAtEverySpeedAndFrameRate() {
        DemoPlayback slow = playing(1);
        DemoPlayback medium = playing(2);
        DemoPlayback fast = playing(4);
        while (fast.state() == State.PLAYING) {
            for (int i = 0; i < 4; i++) slow.advance(FRAME);
            for (int i = 0; i < 2; i++) medium.advance(FRAME);
            fast.advance(FRAME);
            assertSame(fast, slow, "1x at " + fast.seconds());
            assertSame(fast, medium, "2x at " + fast.seconds());
        }
        assertEquals(120, fast.seconds());
    }

    @Test void oneSecondStepsPauseAndStopAtTheEnd() {
        DemoPlayback playback = playing(4);
        playback.advance(SECOND / 8);
        playback.stepSecond();
        assertEquals(State.PAUSED, playback.state());
        assertEquals(1.5, playback.seconds(), "one simulated second at any speed");
        for (int i = 0; i < 118; i++) playback.stepSecond();
        assertEquals(119.5, playback.seconds());
        assertEquals(State.PAUSED, playback.state());
        playback.stepSecond();
        assertEquals(120, playback.seconds());
        assertEquals(State.COMPLETE, playback.state());
        playback.stepSecond();
        assertEquals(120, playback.seconds());
    }

    @Test void nextPhaseGoesToEachGreenAndThenToTheEnd() {
        DemoPlayback playback = playing(1);
        for (double start : new double[] {47.5, 69.5, 100}) {
            playback.nextPhase();
            assertEquals(start, playback.seconds());
            assertEquals(State.PAUSED, playback.state());
            assertEquals(Stage.GREEN, playback.signal().stage());
            assertEquals(0, playback.signal().elapsedSeconds());
        }
        for (int i = 0; i < 2; i++) {
            playback.nextPhase();
            assertEquals(120, playback.seconds());
            assertEquals(State.COMPLETE, playback.state());
        }
    }

    @Test void nextPhaseAlsoLeavesAClearance() {
        DemoPlayback playback = playing(1);
        playback.advance(44 * SECOND);
        assertEquals(Stage.YELLOW, playback.signal().stage());
        playback.nextPhase();
        assertEquals(47.5, playback.seconds());
    }

    @Test void theCycleEndsOnceWithEverythingRedAndDoesNotRepeat() {
        DemoPlayback playback = playing(4);
        playback.advance(Long.MAX_VALUE);
        assertEquals(State.COMPLETE, playback.state());
        assertEquals(120, playback.seconds());
        assertEquals(SignalStatus.COMPLETE, playback.signal());
        List<Vehicle> end = playback.vehicles();
        playback.advance(SECOND);
        playback.pause();
        assertEquals(State.COMPLETE, playback.state());
        assertEquals(120, playback.seconds());
        assertEquals(end, playback.vehicles());
    }

    @Test void playingAgainRepeatsTheSameDemonstration() {
        DemoPlayback playback = playing(1);
        playback.advance(200 * SECOND);
        playback.play();
        assertEquals(State.PLAYING, playback.state());
        assertSame(playing(1), playback, "at the start");
        DemoPlayback fresh = playing(1);
        for (int i = 0; i < 6; i++) {
            playback.advance(11 * SECOND);
            fresh.advance(11 * SECOND);
            assertSame(fresh, playback, "after " + playback.seconds());
        }
    }

    @Test void restartWaitsAtTheBeginningAndKeepsTheSpeed() {
        for (long time : new long[] {30 * SECOND, 200 * SECOND}) {
            DemoPlayback playback = playing(2);
            playback.advance(time);
            playback.restart();
            assertSame(T12Demo.playback(), playback, "restarted");
            assertEquals(2, playback.speed());
        }
    }
}
