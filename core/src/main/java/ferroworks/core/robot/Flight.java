package ferroworks.core.robot;

/**
 * The way of a robot from one point to another. It is known from the start, so nobody has to follow the robot on it:
 * the factory only looks again when it is over, and clients draw it on their own.
 *
 * @param top   how high it goes in between
 * @param start tick at which it begins
 * @param ticks how long it takes
 */
public record Flight(double x0, double y0, double z0, double x1, double y1, double z1, double top, double start, int ticks) {
    /** Ticks in which a robot reaches its speed. */
    private static final double EASE = 8;

    public double end() {
        return start + ticks;
    }

    public static double length(double x0, double y0, double z0, double x1, double y1, double z1) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Which part of the way it has done, from 0 to 1. Slower at both ends. */
    public double part(double time) {
        double t = Math.max(0, Math.min(ticks, time - start)), ease = Math.min(EASE, ticks / 3.0), speed = 1 / (ticks - ease);
        if (t < ease) return speed * t * t / (2 * ease);
        double left = ticks - t;
        return left < ease ? 1 - speed * left * left / (2 * ease) : speed * (t - ease / 2);
    }

    /** Writes the place at a time into the first three numbers. */
    public void at(double time, double[] to) {
        double part = part(time), dx = x1 - x0, dz = z1 - z0, far = Math.sqrt(dx * dx + dz * dz);
        to[0] = x0 + dx * part;
        to[2] = z0 + dz * part;
        if (far < 1 || top <= Math.max(y0, y1)) {
            to[1] = y0 + (y1 - y0) * part;
            return;
        }
        // Up along the first blocks of the way and down along the last ones, but never both at once.
        double up = 2 + top - y0, down = 2 + top - y1, share = Math.min(1, far / (up + down));
        up *= share;
        down *= share;
        to[1] = top - (top - y0) * (1 - smooth(part * far / up)) - (top - y1) * (1 - smooth((1 - part) * far / down));
    }

    private static double smooth(double s) {
        return s >= 1 ? 1 : s * s * (3 - 2 * s);
    }
}
