package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Point;

/**
 * A passenger car at one instant. Lengths are in metres and speeds in metres per second.
 *
 * @param id the same for as long as the car exists
 * @param approach the arm it arrived on
 * @param front how far its front is past the intersection centre, negative while still before it
 * @param centre the middle of the car in the world
 * @param heading the unit direction of travel
 * @param braking whether its brake lights are on, as they are while it waits
 * @param variant from 0 to VARIANTS - 1, for telling cars apart by colour
 */
public record Vehicle(int id, Approach approach, double front, double speed, double length, double width,
        Point centre, Point heading, boolean braking, int variant) {
    public static final int VARIANTS = 5;

    public double rear() {
        return front - length;
    }
}
