package ferroworks.mod.swarm;

import ferroworks.core.swarm.Cell;
import ferroworks.core.swarm.Hive;
import ferroworks.core.swarm.Pollution;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.net.Packets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

/** Shows how far pollution has spread, and the nests that have been found. */
public final class MeterItem extends Item {
    /** Cells along each side of the picture. */
    private static final int SIZE = 25;

    public MeterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, read(FactoryLevel.get(p.serverLevel()), p));
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    private static Packets.Meter read(FactoryLevel l, Player p) {
        int[] air = new int[SIZE * SIZE], nests = new int[SIZE * SIZE];
        for (int i = 0; i < air.length; i++) {
            long cell = Cell.of((p.getBlockX() >> Cell.SHIFT) + i % SIZE - SIZE / 2, (p.getBlockZ() >> Cell.SHIFT) + i / SIZE - SIZE / 2);
            air[i] = (int) Math.min(Integer.MAX_VALUE, (l.factory.pollution.at(cell) + Pollution.UNIT - 1) / Pollution.UNIT);
            nests[i] = (int) l.swarm.hive.nestsIn(cell).stream().filter(n -> n.y != Hive.NO_HEIGHT).count();
        }
        return new Packets.Meter(SIZE, air, nests, (int) (l.swarm.hive.evolution() * 1000));
    }
}
