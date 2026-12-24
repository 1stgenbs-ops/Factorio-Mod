package ferroworks.core;

/** @param timeMs craft time at speed 1, in real milliseconds */
public record Recipe(String name, String category, int timeMs, Stack[] in, Stack[] out) {}
