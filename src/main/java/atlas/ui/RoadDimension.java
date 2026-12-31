package atlas.ui;

import atlas.road.RoadLayout;
import java.math.BigDecimal;
import java.util.OptionalDouble;
import java.util.regex.Pattern;

/** The measurements of a road that are typed in, in metres. */
enum RoadDimension {
    LANE_WIDTH("Lane width", RoadLayout.MIN_LANE_WIDTH, RoadLayout.MAX_LANE_WIDTH) {
        @Override double of(RoadLayout road) {
            return road.laneWidth();
        }

        @Override RoadLayout on(RoadLayout road, double metres) {
            return road.withLaneWidth(metres);
        }
    },
    CORNER_RADIUS("Corner radius", RoadLayout.MIN_CORNER_RADIUS, RoadLayout.MAX_CORNER_RADIUS) {
        @Override double of(RoadLayout road) {
            return road.cornerRadius();
        }

        @Override RoadLayout on(RoadLayout road, double metres) {
            return road.withCornerRadius(metres);
        }
    };

    /** Stricter than Double.parseDouble, which also takes "3d" and "NaN". */
    private static final Pattern NUMBER = Pattern.compile("\\d{1,3}([.,]\\d*)?");

    private final String title;
    private final double min;
    private final double max;

    RoadDimension(String title, double min, double max) {
        this.title = title;
        this.min = min;
        this.max = max;
    }

    abstract double of(RoadLayout road);

    /** A copy of the road with this measurement changed. */
    abstract RoadLayout on(RoadLayout road, double metres);

    /** The typed number, with a decimal point or comma, or empty if a road cannot have it. */
    OptionalDouble parse(String text) {
        String number = text.strip();
        if (!NUMBER.matcher(number).matches()) return OptionalDouble.empty();
        double metres = Double.parseDouble(number.replace(',', '.'));
        return metres >= min && metres <= max ? OptionalDouble.of(metres) : OptionalDouble.empty();
    }

    /** What to do about a text that cannot be used. */
    String advice() {
        return title + " must be a number from " + format(min) + " to " + format(max) + " m.";
    }

    /** Without needless zeros. Does not depend on the locale. */
    static String format(double metres) {
        return BigDecimal.valueOf(metres).stripTrailingZeros().toPlainString();
    }
}
