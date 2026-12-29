package atlas;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ScoringConfigTest {
    private static void assertRejected(double referenceSpeed, double alpha, String field) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> new ScoringConfig(referenceSpeed, alpha));
        assertTrue(error.getMessage().contains(field), error.getMessage());
    }

    @Test void defaultsFollowD03() {
        assertEquals(40, ScoringConfig.DEFAULT.referenceSpeed());
        assertEquals(0.5, ScoringConfig.DEFAULT.alpha());
    }

    @Test void t27RejectsBadAlphaAndNamesIt() {
        for (double alpha : new double[] {-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY})
            assertRejected(40, alpha, "alpha");
    }

    @Test void t27RejectsBadReferenceSpeedAndNamesIt() {
        for (double speed : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
            assertRejected(speed, 0.5, "referenceSpeed");
    }

    @Test void t27AcceptsBothEndsOfTheAlphaRange() {
        assertEquals(0, new ScoringConfig(40, 0).alpha());
        assertEquals(1, new ScoringConfig(40, 1).alpha());
        assertEquals("0.0", Double.toString(new ScoringConfig(40, -0.0).alpha()));
    }
}
