package ferroworks.mod.robot;

import ferroworks.core.node.Node;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.research.ResearchedRecipe;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Marks everything between two corners for construction robots: to take it away, or to put better machines in its place. */
public final class PlannerItem extends AreaItem {
    public enum Mode {
        /** Takes away machines, or whatever robots can carry. */
        MACHINES, EVERYTHING,
        UPGRADE,
        /** Calls off all orders. */
        CANCEL
    }

    /** What the player can choose with the key that turns things. */
    public final List<Mode> modes;

    /** Machines that take the place of others and need nothing more for it. */
    private static final Map<String, String> BETTER = new HashMap<>();

    static {
        for (String way : List.of("transport_belt", "underground_belt", "splitter")) {
            BETTER.put(way, "fast_" + way);
            BETTER.put("fast_" + way, "express_" + way);
        }
        BETTER.put("burner_inserter", "inserter");
        BETTER.put("inserter", "fast_inserter");
        BETTER.put("wooden_chest", "iron_chest");
        BETTER.put("iron_chest", "steel_chest");
        BETTER.put("stone_furnace", "steel_furnace");
        BETTER.put("assembler", "assembler_2");
        BETTER.put("assembler_2", "assembler_3");
        BETTER.put("small_pole", "medium_pole");
    }

    PlannerItem(Properties properties, Mode... modes) {
        super(properties);
        this.modes = List.of(modes);
    }

    public Mode mode(ItemStack s) {
        return modes.get(Math.clamp(s.getOrDefault(Robots.MODE.get(), 0), 0, modes.size() - 1));
    }

    public static Optional<BlockPos> corner(ItemStack s) {
        return Optional.ofNullable(s.get(Robots.CORNER.get()));
    }

    private static void say(Player p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.ferroworks.planner." + key, args), true);
    }

    private static String key(Mode m) {
        return m.name().toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public void turn(ItemStack stack, Player player) {
        int next = (modes.indexOf(mode(stack)) + 1) % modes.size();
        stack.set(Robots.MODE.get(), next);
        say(player, "mode." + key(modes.get(next)));
    }

    @Override
    protected void clear(ItemStack stack, Player player) {
        if (stack.remove(Robots.CORNER.get()) != null) say(player, "cleared");
    }

    @Override
    protected void click(ServerLevel level, Player player, ItemStack stack, BlockPos pos, Direction side) {
        BlockPos from = stack.get(Robots.CORNER.get());
        if (from == null) {
            stack.set(Robots.CORNER.get(), pos.immutable());
            player.displayClientMessage(Component.translatable("message.ferroworks.blueprint.corner"), true);
        } else if (!Blueprint.fits(from, pos)) {
            player.displayClientMessage(Component.translatable("message.ferroworks.blueprint.too_big", Blueprint.MAX_SIDE), true);
        } else {
            stack.remove(Robots.CORNER.get());
            mark(level, player, mode(stack), from, pos);
        }
    }

    /** What robots would put in the place of this machine, or null. */
    public static MachineBlock better(ServerLevel level, MachineBlock is) {
        String name = BETTER.get(is.proto.name());
        if (name == null) return null;
        MachineBlock to = Content.MACHINES.get(name).get();
        return ResearchedRecipe.unlocked(level, to.asItem()) ? to : null;
    }

    /** Gives orders for all blocks between two corners. */
    public static void mark(ServerLevel level, Player player, Mode mode, BlockPos a, BlockPos b) {
        if (!player.mayBuild()) return;
        FactoryLevel home = FactoryLevel.get(level);
        RobotLevel robots = home.robots;
        BlockPos min = BlockPos.min(a, b), max = BlockPos.max(a, b);
        int marked = 0, away = 0;
        // From the top down, so that nothing falls while it is taken away.
        for (int y = max.getY(); y >= min.getY(); y--) {
            for (BlockPos p : BlockPos.betweenClosed(min.getX(), y, min.getZ(), max.getX(), y, max.getZ())) {
                BlockPos pos = p.immutable();
                if (!level.isLoaded(pos) || !player.mayInteract(level, pos)) continue;
                if (mode == Mode.CANCEL) {
                    if (robots.cancel(pos)) marked++;
                    continue;
                }
                Node n = home.factory.at(pos.asLong());
                if (n == null && mode != Mode.EVERYTHING || level.getBlockState(pos).isAir()) {
                    // A ghost in the way of the removal planner goes, too.
                    if (mode != Mode.UPGRADE && robots.cancel(pos)) marked++;
                    continue;
                }
                MachineBlock to = mode != Mode.UPGRADE || !(level.getBlockState(pos).getBlock() instanceof MachineBlock m) ? null : better(level, m);
                if (mode == Mode.UPGRADE && to == null) continue;
                if (!robots.reach(pos)) {
                    away++;
                } else if (mode == Mode.UPGRADE) {
                    robots.upgrade(pos, to, player);
                    marked++;
                } else if (robots.remove(pos, player)) {
                    marked++;
                }
            }
        }
        if (marked == 0 && away == 0) say(player, "nothing." + key(mode));
        else if (marked == 0) say(player, "away");
        else say(player, "marked." + key(mode), marked);
        if (marked > 0) level.playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1, mode == Mode.CANCEL ? 0.8F : 1);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("message.ferroworks.planner.mode." + key(mode(s))).withStyle(ChatFormatting.BLUE));
        for (String line : new String[]{"corners", "mode"}) lines.add(Component.translatable("message.ferroworks.planner.help." + line).withStyle(ChatFormatting.GRAY));
    }
}
