package ferroworks.mod;

import ferroworks.core.Factory;
import ferroworks.mod.net.Packets;

import java.util.function.Supplier;

/** Lets shared code reach the client without loading client classes on a server. */
public final class ClientHooks {
    private ClientHooks() {}

    /** The part of the factory this client can see. Returns null on a dedicated server. */
    public static Supplier<Factory> factory = () -> null;

    /** What the client does with the packets it receives. */
    public interface Receiver {
        void nodes(Packets.Nodes p);

        void lines(Packets.Lines p);

        void arms(Packets.Arms p);
    }

    public static Receiver receiver;
}
