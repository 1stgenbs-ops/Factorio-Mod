package ferroworks.core.node;

/** The control block of a big machine, whose size the player chooses. */
public interface Big {
    Body body();

    /** The machine was completed, changed or broken. */
    void reshaped();
}
