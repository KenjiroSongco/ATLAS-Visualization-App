package atlas.simulation;

import java.util.Random;

/** The moving state of one car. Positions are metres past the intersection centre along its path. */
final class Car {
    final int id;
    /** When it reaches the edge of the simulated road, in seconds. */
    final double arrival;
    final double length;
    final double width;
    final double topSpeed;
    final int variant;
    private final double acceleration;

    double front;
    /** Where the front was one step ago, for drawing times between two steps. */
    double previousFront;
    double speed;
    boolean braking;
    /** It has been found to clear the junction in time, and no longer stops at the line. */
    boolean going;
    /** It has been found not to, and stops at the line although the signal is still green. */
    boolean holding;

    Car(int id, double arrival, Random random) {
        this.id = id;
        this.arrival = arrival;
        length = between(random, 4.2, 4.8);
        width = between(random, 1.72, 1.86);
        topSpeed = between(random, 11.5, 14);
        acceleration = between(random, 1.9, 2.4);
        variant = random.nextInt(Vehicle.VARIANTS);
    }

    private static double between(Random random, double least, double most) {
        return least + random.nextDouble() * (most - least);
    }

    void place(double front, double speed) {
        this.front = front;
        previousFront = front;
        this.speed = speed;
        braking = speed == 0;
    }

    /** The speed one step later with nothing in the way. The car pulls less as it nears its top speed. */
    double accelerated(double speed) {
        double part = speed / topSpeed;
        double pull = acceleration * (1 - part * part * part * part);
        return Math.min(topSpeed, speed + pull * ApproachTraffic.STEP);
    }
}
