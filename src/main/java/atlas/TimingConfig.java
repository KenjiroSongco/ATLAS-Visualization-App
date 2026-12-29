package atlas;

public record TimingConfig(double cycle, double clearance, double min, double max) {
    public static final TimingConfig DEFAULT = new TimingConfig(120, 5, 15, 80);
    public TimingConfig {
        if (!Double.isFinite(cycle) || !Double.isFinite(clearance) ||
            !Double.isFinite(min) || !Double.isFinite(max) ||
            cycle <= 0 || clearance < 0 || min < 0 || max < min)
            throw new IllegalArgumentException("Invalid cycle, clearance or green bounds");
    }

    public double budget(int count) {
        double available = cycle - count * clearance;
        if (count < 1 || !Double.isFinite(available) || available < count * min - 1e-9 ||
            available > count * max + 1e-9)
            throw new IllegalArgumentException("Infeasible for " + count + " phases: " +
                available + " available, need " + (count * min) + " to " + (count * max));
        return Math.clamp(available, count * min, count * max);
    }
}
