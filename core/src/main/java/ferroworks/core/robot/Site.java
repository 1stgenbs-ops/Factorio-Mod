package ferroworks.core.robot;

import ferroworks.core.node.Node;

/** The world that construction robots work on. */
public interface Site {
    enum Result {
        /** The order is carried out. */
        DONE,
        /** It is not possible at the moment. The robot takes everything back, and another one will try later. */
        LATER,
        /** It makes no sense any more, and is forgotten. */
        POINTLESS
    }

    /** What would come of it now, without doing it. */
    Result look(Order o);

    /** @param back gets what the robot has to take away */
    Result work(Order o, Node.ItemSink back);

    /** Robots cannot land where the world is not there at the moment. */
    default boolean there(long pos) {
        return true;
    }

    /** Puts down something that has no place in the factory any more. */
    void drop(long pos, int item, int count);

    /** For a factory without a world. */
    Site NONE = new Site() {
        @Override
        public Result look(Order o) {
            return Result.LATER;
        }

        @Override
        public Result work(Order o, Node.ItemSink back) {
            return Result.LATER;
        }

        @Override
        public void drop(long pos, int item, int count) {}
    };
}
