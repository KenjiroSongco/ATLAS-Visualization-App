package atlas.simulation;

import atlas.simulation.RunEvent.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The latest events of one run. A cycle has far fewer than fit, so those that are ongoing are always kept. */
final class EventLog {
    static final int MOST_EVENTS = 200;

    /** In the order in which they started. Those that are ongoing have no duration yet. */
    private final List<RunEvent> events = new ArrayList<>();
    private int cycle;
    private boolean overrunning;

    private void add(Kind kind, Optional<String> phase, double now, List<String> reasons) {
        if (events.size() == MOST_EVENTS) events.removeFirst();
        events.add(new RunEvent(kind, cycle, phase, now, 0, true, reasons));
    }

    /** From the newest back, as whatever is ongoing began in the current cycle. */
    private void end(Kind kind, double now) {
        for (int i = events.size() - 1; i >= 0 && events.get(i).cycle() == cycle; i--)
            if (events.get(i).kind() == kind && events.get(i).ongoing()) events.set(i, events.get(i).at(now, false));
    }

    /** @param fallbackReasons empty if the plan did not have to fall back */
    void cycleStarted(int cycle, double now, List<String> fallbackReasons) {
        this.cycle = cycle;
        add(Kind.CYCLE, Optional.empty(), now, List.of());
        if (!fallbackReasons.isEmpty()) add(Kind.FALLBACK, Optional.empty(), now, fallbackReasons);
    }

    void cycleEnded(double now) {
        end(Kind.CYCLE, now);
        end(Kind.FALLBACK, now);
    }

    boolean overrunning() {
        return overrunning;
    }

    void overrunStarted(String phase, double now) {
        overrunning = true;
        add(Kind.CLEARANCE_OVERRUN, Optional.of(phase), now, List.of());
    }

    void overrunEnded(double now) {
        overrunning = false;
        end(Kind.CLEARANCE_OVERRUN, now);
    }

    /** Oldest first. */
    List<RunEvent> events(double now) {
        return events.stream().map(event -> event.ongoing() ? event.at(now, true) : event).toList();
    }
}
