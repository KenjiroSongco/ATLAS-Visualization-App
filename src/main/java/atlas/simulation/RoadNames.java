package atlas.simulation;

import atlas.road.Approach;
import atlas.road.Movement;
import atlas.road.Turn;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** What arms, turns and movements are called in messages and on screen. */
public final class RoadNames {
    private RoadNames() {}

    /** Such as "North". */
    public static String of(Approach approach) {
        return capitalized(approach);
    }

    /** Such as "Left". */
    public static String of(Turn turn) {
        return capitalized(turn);
    }

    /** Such as "North left". */
    public static String of(Movement movement) {
        return of(movement.approach()) + " " + lowerCase(movement.turn());
    }

    /** A measurement to the centimetre, without needless zeros or the unit. */
    static String metres(double metres) {
        return BigDecimal.valueOf(metres).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String capitalized(Enum<?> constant) {
        return constant.name().charAt(0) + lowerCase(constant).substring(1);
    }

    private static String lowerCase(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }
}
