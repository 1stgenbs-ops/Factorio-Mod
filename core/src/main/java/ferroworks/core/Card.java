package ferroworks.core;

/** An upgrade for a machine. All numbers are in percent and add up. */
public record Card(int speed, int power, int pollution, int extra) {}
