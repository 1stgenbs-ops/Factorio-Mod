package ferroworks.mod.block;

import ferroworks.core.Factory;
import ferroworks.core.Proto;
import ferroworks.core.Proto.Kind;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Big;
import ferroworks.core.node.Chest;
import ferroworks.core.node.Crafter;
import ferroworks.core.node.Filtered;
import ferroworks.core.node.Machine;
import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Gears;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What players do to machines that already stand: turn them, put better ones in their place, and copy their settings. */
public final class Handling {
    private Handling() {}

    /** What the keys do to the machine that the player looks at. */
    public enum Deed { TURN, TURN_BACK, COPY, PASTE }

    private record Copied(Proto from, Blueprint.Settings settings) {}

    /** What each player has copied last. It is gone when the server stops. */
    private static final Map<UUID, Copied> COPIED = new HashMap<>();

    private static void say(Player p, String key, Object... with) {
        p.displayClientMessage(Component.translatable("message.ferroworks." + key, with), true);
    }

    private static boolean may(ServerLevel level, Player p, BlockPos pos) {
        return p.mayBuild() && !p.isSpectator() && level.isLoaded(pos) && p.canInteractWithBlock(pos, 1) && level.mayInteract(p, pos);
    }

    public static void act(ServerPlayer p, BlockPos pos, Deed deed) {
        ServerLevel level = p.serverLevel();
        if (!may(level, p, pos)) return;
        Factory f = FactoryLevel.get(level).factory;
        Node n = f.whole(f.at(pos.asLong()));
        if (n == null || !(level.getBlockState(BlockPos.of(n.pos)).getBlock() instanceof MachineBlock block)) return;
        switch (deed) {
            case TURN, TURN_BACK -> turn(level, p, n, block, deed == Deed.TURN_BACK);
            case COPY -> copy(level, p, n);
            case PASTE -> paste(level, p, n);
        }
    }

    // ---- Turning ----

    /** A complete larger machine would fall apart if its control block turned away. */
    private static boolean isFixed(Node n) {
        return n instanceof Big b && b.body() != null && (b.body().complete() || b.body().shape.isWhole()) || n instanceof Crafter c && c.proto.isHall() && !c.machines().isEmpty();
    }

    private static void turn(ServerLevel level, Player p, Node n, MachineBlock block, boolean back) {
        if (block.looksAnyWay()) {
            say(p, "turn.same");
            return;
        }
        if (isFixed(n)) {
            say(p, "turn.big");
            return;
        }
        BlockPos pos = BlockPos.of(n.pos);
        // Both ends of an underground belt and both halves of a splitter turn round together.
        BeltNode mate = n instanceof BeltNode b && block.proto.kind() != Kind.BELT ? FactoryLevel.get(level).factory.mate(b) : null;
        boolean round = mate != null || block.proto.kind() == Kind.UNDERGROUND || block.proto.kind() == Kind.TUNNEL;
        turn(level, pos, round, back);
        if (mate != null) turn(level, BlockPos.of(mate.pos), true, back);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1, 0.8F);
    }

    private static void turn(ServerLevel level, BlockPos pos, boolean round, boolean back) {
        BlockState s = level.getBlockState(pos);
        if (s.hasProperty(MachineBlock.UPRIGHT)) {
            // From one of the three axes to the next.
            Direction.Axis[] all = Direction.Axis.values();
            Direction.Axis next = all[(MachineBlock.direction(MachineBlock.dir(s)).getAxis().ordinal() + (back ? 2 : 1)) % 3];
            if (Gears.clash(level, ((MachineBlock) s.getBlock()).proto, pos, next)) return;
            level.setBlockAndUpdate(pos, MachineBlock.along(s, next));
            return;
        }
        Direction d = s.getValue(MachineBlock.FACING);
        s = s.setValue(MachineBlock.FACING, round ? d.getOpposite() : back ? d.getCounterClockWise() : d.getClockWise());
        // What was the entrance is the exit now.
        if (((MachineBlock) s.getBlock()).proto.kind() == Kind.UNDERGROUND) s = s.cycle(MachineBlock.EXIT);
        level.setBlockAndUpdate(pos, s);
    }

    // ---- Replacing ----

    /** Puts the machine in the hand of a player in the place of this one. Returns false when that is not allowed. */
    static boolean replace(ServerLevel level, Player p, ItemStack stack, MachineBlock with, BlockPos pos) {
        FactoryLevel home = FactoryLevel.get(level);
        Node old = home.factory.at(pos.asLong());
        if (old == null || !may(level, p, pos) || EventHooks.onBlockPlace(p, BlockSnapshot.create(level.dimension(), level, pos), Direction.UP)) return false;
        ItemStack back = new ItemStack(Content.MACHINES.get(old.proto.name()).get());
        home.replace(old, with, (item, n) -> Content.stacks(home.factory.catalog, item, n, p.getInventory()::placeItemBackInInventory));
        if (p instanceof ServerPlayer s) CriteriaTriggers.PLACED_BLOCK.trigger(s, pos, stack);
        if (!p.hasInfiniteMaterials()) {
            stack.shrink(1);
            p.getInventory().placeItemBackInInventory(back);
        }
        SoundType sound = with.defaultBlockState().getSoundType(level, pos, p);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        return true;
    }

    // ---- Settings ----

    private static boolean hasSettings(Node n) {
        return n instanceof Crafter c && !c.isFurnace() || n instanceof Chest || n instanceof Filtered && (!(n instanceof BeltNode b) || b.isSplitter())
                || n instanceof Machine m && m.cardSlots() > 0;
    }

    private static Component name(Proto p) {
        return Content.MACHINES.get(p.name()).get().getName();
    }

    private static void copy(ServerLevel level, Player p, Node block) {
        Node n = block.master();
        if (!hasSettings(n)) {
            say(p, "settings.none");
            return;
        }
        Factory f = FactoryLevel.get(level).factory;
        COPIED.put(p.getUUID(), new Copied(n.proto, Blueprint.Settings.of(f, n).anySize()));
        say(p, "settings.copied", name(n.proto));
        level.playSound(null, p.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.6F, 1.2F);
    }

    private static void paste(ServerLevel level, Player p, Node block) {
        Node n = block.master();
        Copied c = COPIED.get(p.getUUID());
        if (c == null) {
            say(p, "settings.empty");
            return;
        }
        if (c.from.kind() != n.proto.kind() || !c.from.category().equals(n.proto.category())) {
            say(p, "settings.other", name(c.from));
            return;
        }
        FactoryLevel home = FactoryLevel.get(level);
        c.settings.apply(home.factory, n, p.getInventory()::placeItemBackInInventory);
        home.factory.nets();
        int[] missing = {0};
        c.settings.applyCards(home.factory, n, (item, wanted) -> {
            int have = BlueprintItem.pay(p, item, wanted);
            missing[0] += wanted - have;
            return have;
        });
        home.show(n);
        if (missing[0] > 0) say(p, "settings.cards", missing[0]);
        else say(p, "settings.pasted", name(c.from));
        level.playSound(null, BlockPos.of(n.pos), SoundEvents.ITEM_FRAME_ROTATE_ITEM, SoundSource.BLOCKS, 1, 1.2F);
    }

    /** A player has left. */
    public static void forget(Player p) {
        COPIED.remove(p.getUUID());
    }
}
