package ferroworks.core.node;

/** The control block of a big machine, whose size the player chooses. */
public interface Big {
    Body body();

    /** The machine was completed, changed or broken. */
    void reshaped();

    /** Something was placed or taken away in front of one of its input and output blocks. */
    default void beside(Port p) {}
}
