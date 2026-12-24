package ferroworks.core.node;

/** Something that can be told to move only one kind of item. */
public interface Filtered {
    /** The only item that is moved, or 0 for all. */
    int filter();

    void setFilter(int item);
}
