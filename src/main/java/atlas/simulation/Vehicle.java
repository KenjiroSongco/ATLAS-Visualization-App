package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Point;

/**
 * A vehicle at one instant. Lengths are in metres and speeds in metres per second.
 *
 * @param id the same for as long as the vehicle exists
 * @param type what kind of vehicle it is, for drawing it. The size is given on its own.
 * @param approach the arm it arrived on
 * @param front how far its front is past the intersection centre, negative while still before it
 * @param centre the middle of the vehicle in the world
 * @param heading the unit direction in which it points
 * @param braking whether its brake lights are on, as they are while it waits
 * @param variant from 0 to VARIANTS - 1, for telling vehicles apart by colour
 */
public record Vehicle(int id, VehicleType type, Approach approach, double front, double speed, double length,
        double width, Point centre, Point heading, boolean braking, int variant) {
    public static final int VARIANTS = 5;

    /** A passenger car, as in the demonstrations. */
    Vehicle(int id, Approach approach, double front, double speed, double length, double width,
            Point centre, Point heading, boolean braking, int variant) {
        this(id, VehicleType.CAR, approach, front, speed, length, width, centre, heading, braking, variant);
    }

    public double rear() {
        return front - length;
    }

    /** At 5 km/h or less, the limit that queues and analytics use. */
    public boolean slow() {
        return speed <= LaneQueue.MOST_SPEED;
    }

    public boolean stopped() {
        return speed == 0;
    }
}
