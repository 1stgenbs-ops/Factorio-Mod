package ferroworks.mod;

import ferroworks.core.Factory;
import ferroworks.core.Research;
import ferroworks.mod.net.Packets;

import net.minecraft.core.RegistryAccess;

import java.util.function.Supplier;

/** Lets shared code reach the client without loading client classes on a server. */
public final class ClientHooks {
    private ClientHooks() {}

    /** The part of the factory this client can see. Returns null on a dedicated server. */
    public static Supplier<Factory> factory = () -> null;

    /** What this client knows about research. */
    public static Supplier<Research> research = Research::new;

    /** Opens the Field Manual. Does nothing on a dedicated server. */
    public static Runnable manual = () -> {};

    /** What the client does with the packets it receives. */
    public interface Receiver {
        void nodes(Packets.Nodes p);

        void lines(Packets.Lines p);

        void arms(Packets.Arms p);

        void big(Packets.Big p);

        void preview(Packets.Preview p);

        void aims(Packets.Aims p);

        void flights(Packets.Flights p);

        void orders(Packets.Orders p);

        void beams(Packets.Beams p);

        void meter(Packets.Meter p);

        void circuitWires(Packets.CircuitWires p);

        void trainState(Packets.TrainState p);

        void trains(Packets.Trains p);

        void rockets(Packets.Rockets p);

        void circuitState(Packets.CircuitState p);

        void research(Packets.ResearchState p, RegistryAccess registries);
    }

    public static Receiver receiver;
}
