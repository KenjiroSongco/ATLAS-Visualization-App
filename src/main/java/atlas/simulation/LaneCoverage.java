package atlas.simulation;

import atlas.SpeedSummary;

/**
 * What the sensors have measured so far in one cycle for one lane and phase.
 *
 * @param speed in km/h, with how many samples were due, arrived, were empty or got lost
 */
public record LaneCoverage(PhaseLane lane, SpeedSummary speed) {}
