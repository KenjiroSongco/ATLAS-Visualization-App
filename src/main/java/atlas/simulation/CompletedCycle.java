package atlas.simulation;

/**
 * How long a cycle was meant to take and how long it took, in seconds. The difference is the time for which
 * clearances were held.
 *
 * @param index counting from 0
 */
public record CompletedCycle(int index, double plannedSeconds, double realizedSeconds) {}
