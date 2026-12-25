package ferroworks.core.fluid;

/** A machine that turns steam into as much electricity as its network asks for. */
public interface Generator {
    /** Sets steam aside for this tick and returns the energy it could give. */
    long reserve();

    /** What {@link #reserve} has returned. */
    long reserved();

    /** Makes this much of it and lets the rest of the steam go. */
    void produce(long joules);
}
