package atlas.baseline;

class AdapterCheck {
    public static void main(String[] args) { verify(); }
    static void verify() {
        Phase[] phases = {new Phase("N",97,0), new Phase("E",1,0),
                          new Phase("S",1,0), new Phase("W",1,0)};
        double[] result = new TrafficLightAlgorithm().calculateGreenTimes(phases);
        if (result.length != 4) throw new AssertionError("Missing phase");
        for (int i = 0; i < 4; i++) {
            if (!Double.isFinite(result[i]) || Math.abs(result[i] - (i == 0 ? 55 : 15)) > 1e-6)
                throw new AssertionError("Unexpected duration for phase " + i);
        }
    }
}
