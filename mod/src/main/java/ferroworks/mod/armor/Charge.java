package ferroworks.mod.armor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What the equipment of an armour holds at the moment.
 *
 * @param energy in kilojoules
 * @param shield in tenths of a health
 * @param firm   true while belts do not move whoever wears it
 */
public record Charge(int energy, int shield, boolean firm) {
    public static final Charge EMPTY = new Charge(0, 0, false);
    static final Codec<Charge> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("energy").forGetter(Charge::energy), Codec.INT.optionalFieldOf("shield", 0).forGetter(Charge::shield),
            Codec.BOOL.optionalFieldOf("firm", false).forGetter(Charge::firm)).apply(i, Charge::new));
    static final StreamCodec<ByteBuf, Charge> STREAM = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Charge::energy, ByteBufCodecs.VAR_INT, Charge::shield, ByteBufCodecs.BOOL, Charge::firm, Charge::new);

    public Charge energy(int to) {
        return new Charge(to, shield, firm);
    }
}
