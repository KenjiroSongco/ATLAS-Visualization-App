package atlas;

import java.util.OptionalDouble;

/**
 * One phase's traffic input: the queue at the start of the cycle and the previous cycle's average
 * speed in km/h. An empty speed means no data; an invalid speed is rejected, never treated as empty.
 */
public record TrafficObservation(String label, int queue, OptionalDouble speed) {
    public TrafficObservation {
        if (label == null || label.isBlank()) throw new IllegalArgumentException("Missing label");
        label = label.strip();
        if (queue < 0) throw new IllegalArgumentException("Negative queue for " + label);
        if (speed == null) throw new IllegalArgumentException("Null speed for " + label);
        if (speed.isPresent()) {
            double value = speed.getAsDouble();
            if (!Double.isFinite(value) || value < 0)
                throw new IllegalArgumentException("Invalid speed for " + label);
            speed = OptionalDouble.of(value + 0.0); // turns -0.0 into 0.0
        }
    }
}
