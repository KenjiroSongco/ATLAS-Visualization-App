package atlas.simulation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.road.Approach;
import atlas.road.RoadPreset;
import atlas.simulation.DemoPlayback.State;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Going back to a time that was reached before, against playbacks that never went back. */
class ReplayTest {
    private static final long STEP_NANOS = JunctionRun.STEP_NANOS;
    private static final long SECOND = TrafficSimulation.NANOS_PER_SECOND;
    /** Never a whole number of simulation steps. */
    private static final long FRAME = 16_666_667;

    private enum Kind {
        T12, ADVANCED, SINGLE, FIXED, ADAPTIVE;

        DemoPlayback playback() {
            return switch (this) {
                case T12 -> T12Demo.playback();
                case ADVANCED -> AdvancedDemo.playback();
                case SINGLE -> mixed().playback(CycleMode.SINGLE);
                case FIXED -> mixed().playback(CycleMode.FIXED);
                case ADAPTIVE -> mixed().playback(CycleMode.ADAPTIVE);
            };
        }

        boolean repeats() {
            return this == FIXED || this == ADAPTIVE;
        }
    }

    private static RoadScenario mixed() {
        return ScenarioDraft.of(RoadPreset.STANDARD_URBAN.layout()).withVehicles(VehiclePreset.CITY_STREETS.mix())
                .withDemand(Demand.USUAL.withSeed(5)).build();
    }

    /** Too slow to cross this wide junction during a clearance. */
    private static RoadScenario bicycles() {
        ArmDemand most = new ArmDemand(ArmDemand.MAX_QUEUE, ArmDemand.MAX_RATE, ArmDemand.MAX_RATE, Map.of());
        return ScenarioDraft.of(RoadPreset.DEDICATED_TURNS.layout())
                .withDemand(new Demand(Map.of(Approach.NORTH, most, Approach.EAST, most,
                        Approach.SOUTH, most, Approach.WEST, most), new Surge(0, 1, 0), 7))
                .withVehicles(new VehicleMix(Map.of(VehicleType.BICYCLE, 100))).build();
    }

    private static void assertSame(DemoPlayback expected, DemoPlayback actual, String what) {
        assertEquals(expected.nanos(), actual.nanos(), what);
        assertEquals(expected.state(), actual.state(), what);
        assertEquals(expected.cycleIndex(), actual.cycleIndex(), what);
        assertEquals(expected.cycleSeconds(), actual.cycleSeconds(), what);
        assertEquals(expected.previousCycle(), actual.previousCycle(), what);
        assertEquals(expected.plan(), actual.plan(), what);
        assertEquals(expected.planSeconds(), actual.planSeconds(), what);
        assertEquals(expected.adaptivePlan(), actual.adaptivePlan(), what);
        assertEquals(expected.explanation(), actual.explanation(), what);
        assertEquals(expected.signal(), actual.signal(), what);
        assertEquals(expected.holding(), actual.holding(), what);
        assertEquals(expected.overruns(), actual.overruns(), what);
        assertEquals(expected.vehicles(), actual.vehicles(), what);
        assertEquals(expected.waitingOutside(), actual.waitingOutside(), what);
        assertEquals(expected.coverage(), actual.coverage(), what);
        assertEquals(expected.analytics(), actual.analytics(), what);
        assertEquals(expected.unfinished(0, 200), actual.unfinished(0, 200), what);
        assertEquals(expected.recentTrips(), actual.recentTrips(), what);
        assertEquals(expected.events(), actual.events(), what);
    }

    /** Plays on at 1x, frame by frame, and pauses. */
    private static void watchTo(DemoPlayback playback, long nanos) {
        playback.play();
        while (playback.nanos() < nanos) {
            assertEquals(DemoPlayback.State.PLAYING, playback.state(), "ended before " + nanos + " ns");
            playback.advance(Math.min(FRAME, nanos - playback.nanos()));
        }
        playback.pause();
    }

    /** Plays on at 1x in one go, and pauses. */
    private static void skipTo(DemoPlayback playback, long nanos) {
        playback.play();
        playback.advance(nanos - playback.nanos());
        playback.pause();
    }

    private static Replay finished(Replay replay) {
        while (replay.advance()) assertFalse(replay.ready());
        return replay;
    }

    private static void seek(DemoPlayback playback, long nanos) {
        assertTrue(playback.commit(finished(playback.prepareReplay(nanos))));
    }

    private static DemoPlayback t12At(long nanos) {
        DemoPlayback playback = T12Demo.playback();
        skipTo(playback, nanos);
        return playback;
    }

    // The same as the original

    @ParameterizedTest
    @EnumSource(Kind.class)
    void everyInstantLooksAsItDidAtFirst(Kind kind) {
        DemoPlayback replayed = kind.playback();
        var instants = new TreeSet<>(List.of(0L, 1L, STEP_NANOS - 1, STEP_NANOS, STEP_NANOS + 1, 33_333_333_333L));
        for (int i = 0; i < 6; i++) { // into the second cycle, if there is one
            replayed.nextPhase();
            instants.add(replayed.nanos() - 1);
            instants.add(replayed.nanos());
        }
        if (kind.repeats()) skipTo(replayed, replayed.nanos() + 200 * SECOND + 7);
        long tip = replayed.nanos();
        instants.add(tip);

        DemoPlayback watched = kind.playback();
        for (long nanos : instants) {
            watchTo(watched, nanos);
            seek(replayed, nanos);
            assertSame(watched, replayed, kind + " at " + nanos);
            assertEquals(tip, replayed.recordedNanos());
        }
        assertEquals(kind.repeats() ? State.PAUSED : State.COMPLETE, replayed.state());
        if (kind.repeats()) assertTrue(replayed.cycleIndex() >= 2);
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aReplayGoesOnLikeTheOriginalBeyondWhatWasRecorded(Kind kind) {
        long tip = 70 * SECOND + 5;
        DemoPlayback untouched = kind.playback();
        DemoPlayback replayed = kind.playback();
        skipTo(replayed, tip);
        seek(replayed, 31_234_567_891L);
        for (long nanos : new long[] {50 * SECOND + 1, tip, tip + 1, 119 * SECOND, 380 * SECOND}) {
            watchTo(replayed, Math.min(nanos, 119 * SECOND));
            skipTo(replayed, nanos);
            skipTo(untouched, nanos);
            assertSame(untouched, replayed, kind + " at " + nanos);
            assertEquals(Math.max(tip, replayed.nanos()), replayed.recordedNanos());
        }
        assertEquals(!kind.repeats(), replayed.state() == State.COMPLETE);
        if (kind.repeats()) assertTrue(replayed.cycleIndex() >= 2);
        assertEquals(kind == Kind.ADAPTIVE, replayed.adaptivePlan().isPresent());
    }

    @Test void aHeldClearanceIsReplayedAndEndsAsBefore() {
        DemoPlayback watched = bicycles().playback(CycleMode.ADAPTIVE);
        watched.play();
        while (!watched.holding()) {
            assertTrue(watched.cycleIndex() < 3, "no clearance was held");
            watched.advance(STEP_NANOS);
        }
        watched.advance(STEP_NANOS / 3);
        watched.pause();
        assertTrue(watched.holdSeconds() > 0);

        DemoPlayback replayed = bicycles().playback(CycleMode.ADAPTIVE);
        skipTo(replayed, watched.nanos() + 100 * SECOND);
        seek(replayed, watched.nanos());
        assertSame(watched, replayed, "during the hold");
        assertEquals(watched.holdSeconds(), replayed.holdSeconds());
        for (int seconds : new int[] {1, 30, 120}) {
            long nanos = watched.nanos() + seconds * SECOND;
            skipTo(watched, nanos);
            skipTo(replayed, nanos);
            assertSame(watched, replayed, "after " + nanos);
        }
    }

    // What is recorded

    @Test void theFurthestTimeReachedIsRecordedUntilTheRunStartsAgain() {
        DemoPlayback playback = T12Demo.playback();
        assertEquals(0, playback.recordedNanos());
        skipTo(playback, 10 * SECOND);
        assertEquals(10 * SECOND, playback.recordedNanos());
        playback.stepSecond();
        assertEquals(11 * SECOND, playback.recordedNanos());
        playback.nextPhase();
        assertEquals(47_500_000_000L, playback.recordedNanos());

        seek(playback, 5 * SECOND);
        playback.stepSecond();
        assertEquals(6 * SECOND, playback.nanos());
        assertEquals(47_500_000_000L, playback.recordedNanos());
        playback.nextPhase();
        playback.nextPhase();
        assertEquals(69_500_000_000L, playback.recordedNanos());

        skipTo(playback, 500 * SECOND);
        assertEquals(120 * SECOND, playback.recordedNanos());
        playback.play();
        assertEquals(0, playback.recordedNanos(), "played again");
        playback.advance(SECOND);
        playback.restart();
        assertEquals(0, playback.recordedNanos(), "restarted");
    }

    @Test void goingBackKeepsTheSpeedAndIsPausedOrComplete() {
        DemoPlayback playback = T12Demo.playback();
        playback.cycleSpeed();
        playback.play();
        playback.advance(100 * SECOND);
        assertEquals(State.COMPLETE, playback.state());
        Replay replay = finished(playback.prepareReplay(30 * SECOND));
        assertEquals(120 * SECOND, playback.nanos(), "nothing changes before the commit");
        assertEquals(State.COMPLETE, playback.state());
        assertTrue(playback.commit(replay));
        assertEquals(30 * SECOND, playback.nanos());
        assertEquals(State.PAUSED, playback.state());
        assertEquals(2, playback.speed());

        playback.play();
        playback.advance(SECOND);
        assertEquals(32 * SECOND, playback.nanos(), "it goes on instead of starting again");
        playback.prepareReplay(0);
        assertEquals(State.PAUSED, playback.state(), "paused at once");
        seek(playback, 120 * SECOND);
        assertEquals(State.COMPLETE, playback.state());
        seek(playback, 0);
        assertSame(T12Demo.playback(), playback, "at the start");
        assertEquals(120 * SECOND, playback.recordedNanos());
    }

    @Test void onlyRecordedTimesCanBeReplayed() {
        DemoPlayback playback = t12At(10 * SECOND);
        Replay wanted = playback.prepareReplay(5 * SECOND);
        for (long bad : new long[] {-1, 10 * SECOND + 1, Long.MIN_VALUE, Long.MAX_VALUE})
            assertThrows(IllegalArgumentException.class, () -> playback.prepareReplay(bad));
        assertTrue(playback.commit(finished(wanted)), "the last valid request still counts");

        playback.play();
        assertThrows(IllegalArgumentException.class, () -> playback.prepareReplay(-1));
        assertEquals(State.PLAYING, playback.state());
    }

    // Cancelled and out of date

    private enum Newer {
        REQUEST(playback -> playback.prepareReplay(7 * SECOND)),
        RESTART(DemoPlayback::restart),
        PLAY(DemoPlayback::play),
        ADVANCE(playback -> {
            playback.play();
            playback.advance(FRAME);
        }),
        PLAY_AND_PAUSE(playback -> {
            playback.play();
            playback.pause();
        }),
        STEP(DemoPlayback::stepSecond),
        NEXT_PHASE(DemoPlayback::nextPhase);

        final Consumer<DemoPlayback> action;

        Newer(Consumer<DemoPlayback> action) {
            this.action = action;
        }
    }

    @ParameterizedTest
    @EnumSource(Newer.class)
    void aReplayNeverOverwritesAnythingNewer(Newer newer) {
        DemoPlayback playback = t12At(20 * SECOND);
        DemoPlayback expected = t12At(20 * SECOND);
        Replay early = finished(playback.prepareReplay(5 * SECOND));
        newer.action.accept(playback);
        newer.action.accept(expected);
        assertTrue(early.cancelled());
        assertFalse(playback.commit(early));
        assertSame(expected, playback, newer + "");
        assertEquals(expected.recordedNanos(), playback.recordedNanos());
    }

    @Test void playingAgainAfterTheEndAlsoCancelsAReplay() {
        DemoPlayback playback = t12At(200 * SECOND);
        Replay replay = finished(playback.prepareReplay(5 * SECOND));
        playback.play();
        assertFalse(playback.commit(replay));
        assertEquals(0, playback.nanos());
        assertEquals(State.PLAYING, playback.state());
    }

    @Test void onlyTheLastRequestCounts() {
        DemoPlayback playback = t12At(20 * SECOND);
        Replay first = playback.prepareReplay(5 * SECOND);
        assertTrue(first.advance());
        Replay second = finished(playback.prepareReplay(8 * SECOND));
        assertFalse(first.advance(), "it has been cancelled");
        assertTrue(playback.commit(second));
        assertFalse(playback.commit(first));
        assertFalse(playback.commit(second), "only once");
        assertEquals(8 * SECOND, playback.nanos());
    }

    @Test void aReplayIsCommittedOnlyWhenReadyAndOnlyToItsOwnPlayback() {
        DemoPlayback playback = t12At(20 * SECOND);
        Replay replay = playback.prepareReplay(5 * SECOND);
        assertEquals(5 * SECOND, replay.targetNanos());
        assertFalse(playback.commit(replay));
        assertTrue(replay.advance());
        assertFalse(playback.commit(replay));
        assertEquals(20 * SECOND, playback.nanos());

        playback.pause();
        playback.cycleSpeed();
        playback.advance(SECOND); // does nothing while paused
        finished(replay);
        DemoPlayback other = t12At(20 * SECOND);
        assertFalse(other.commit(replay));
        assertEquals(20 * SECOND, other.nanos());
        assertTrue(playback.commit(replay), "still wanted");
        assertEquals(5 * SECOND, playback.nanos());
        assertEquals(2, playback.speed());
    }

    @Test void aCancelledReplayStopsAndIsNeverShown() {
        int[] made = {0};
        var playback = new DemoPlayback(() -> {
            made[0]++;
            return AdvancedDemo.run(55);
        });
        skipTo(playback, 20 * SECOND);
        Replay unstarted = playback.prepareReplay(5 * SECOND);
        assertEquals(1, made[0], "the traffic is not created by the request");
        unstarted.cancel();
        assertFalse(unstarted.advance());
        assertEquals(1, made[0]);

        Replay halfway = playback.prepareReplay(5 * SECOND);
        assertTrue(halfway.advance());
        assertEquals(2, made[0]);
        halfway.cancel();
        assertFalse(halfway.advance());
        assertFalse(halfway.ready());

        Replay ready = finished(playback.prepareReplay(5 * SECOND));
        assertTrue(ready.ready());
        ready.cancel();
        for (Replay replay : List.of(unstarted, halfway, ready)) assertFalse(playback.commit(replay));
        assertEquals(20 * SECOND, playback.nanos());
    }

    @Test void aReplayIsWorkedOutOnAnotherThreadWhileThePlaybackIsInUse() throws Exception {
        DemoPlayback playback = Kind.ADAPTIVE.playback();
        skipTo(playback, 200 * SECOND);
        List<Vehicle> before = playback.vehicles();
        Replay replay = playback.prepareReplay(150 * SECOND + 1);
        CompletableFuture<Replay> work = CompletableFuture.supplyAsync(() -> finished(replay));
        for (int i = 0; i < 1000 && !work.isDone(); i++) assertEquals(before, playback.vehicles());
        assertTrue(playback.commit(work.get(30, TimeUnit.SECONDS)));
        DemoPlayback expected = Kind.ADAPTIVE.playback();
        skipTo(expected, 150 * SECOND + 1);
        assertSame(expected, playback, "committed");

        Replay stale = playback.prepareReplay(190 * SECOND);
        work = CompletableFuture.supplyAsync(() -> finished(stale));
        playback.stepSecond();
        expected.stepSecond();
        assertFalse(playback.commit(work.get(30, TimeUnit.SECONDS)));
        assertSame(expected, playback, "stepped meanwhile");
    }
}
