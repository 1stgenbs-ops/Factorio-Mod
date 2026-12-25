package ferroworks.mod.blueprint;

import ferroworks.core.Factory;
import ferroworks.core.Proto.Kind;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Giants;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.robot.AreaItem;
import ferroworks.mod.robot.BookItem;
import ferroworks.mod.robot.RobotLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Right-click two corners to copy what is between them, then right-click to build copies. */
public class BlueprintItem extends AreaItem {
    public BlueprintItem(Properties properties) {
        super(properties);
    }

    @Override
    public void turn(ItemStack stack, Player player) {
        set(stack, get(stack).turned());
    }

    public static Blueprint get(ItemStack s) {
        if (s.getItem() instanceof BookItem) return BookItem.print(s);
        return s.getOrDefault(Content.BLUEPRINT_DATA.get(), Blueprint.EMPTY);
    }

    /** Returns false when a book has no room for it. */
    public static boolean set(ItemStack s, Blueprint b) {
        if (s.getItem() instanceof BookItem) return BookItem.set(s, b);
        s.set(Content.BLUEPRINT_DATA.get(), b);
        return true;
    }

    /** The bottom middle of a paste, for a click on this side of this block. */
    public static BlockPos target(Level level, BlockPos clicked, Direction side) {
        return level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(side);
    }

    static void say(Player p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.ferroworks.blueprint." + key, args), true);
    }

    @Override
    protected void click(ServerLevel level, Player player, ItemStack stack, BlockPos pos, Direction side) {
        Blueprint b = get(stack);
        if (!b.blocks().isEmpty()) {
            paste(level, player, b, target(level, pos, side));
        } else if (b.corner().isEmpty() && Blueprint.needsPlan(level, pos)) {
            paste(level, player, Blueprint.plan(level, pos), Blueprint.planTarget(level, pos));
        } else if (b.corner().isEmpty() && FactoryLevel.get(level).isApart(pos)) {
            // What comes next needs another tool.
            player.displayClientMessage(FactoryLevel.get(level).fault(pos).copy().withStyle(ChatFormatting.GREEN), true);
        } else if (b.corner().isEmpty()) {
            set(stack, new Blueprint(Optional.of(pos.immutable()), BlockPos.ZERO, List.of(), 0, List.of()));
            say(player, "corner");
        } else if (!Blueprint.fits(b.corner().get(), pos)) {
            say(player, "too_big", Blueprint.MAX_SIDE);
        } else {
            Blueprint made = Blueprint.copy(level, FactoryLevel.get(level).factory, b.corner().get(), pos);
            if (made == null) {
                say(player, "too_many", Blueprint.MAX_BLOCKS);
            } else if (made.blocks().isEmpty()) {
                set(stack, Blueprint.EMPTY);
                say(player, "nothing");
            } else if (!set(stack, made)) {
                say(player, "book.full");
            } else {
                say(player, "saved", made.blocks().size());
                level.playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1, 1);
            }
        }
    }

    @Override
    protected void clear(ItemStack stack, Player player) {
        if (get(stack).equals(Blueprint.EMPTY)) return;
        set(stack, Blueprint.EMPTY);
        say(player, "cleared");
    }

    /** Builds what fits and what the player has blocks for. Clicking again adds the rest. */
    public static void paste(ServerLevel level, Player player, Blueprint b, BlockPos at) {
        if (!player.mayBuild()) return;
        Factory f = FactoryLevel.get(level).factory;
        RobotLevel robots = FactoryLevel.get(level).robots;
        BlockPos origin = b.origin(at);
        int placed = 0, blocked = 0, ordered = 0;
        Map<Item, Integer> missing = new LinkedHashMap<>();
        for (Blueprint.Entry e : b.blocks()) {
            BlockPos pos = origin.offset(b.turnedOffset(e.offset()));
            BlockState wanted = e.state().rotate(level, pos, b.rotation()), there = level.isLoaded(pos) ? level.getBlockState(pos) : null;
            if (there == null || level.isOutsideBuildHeight(pos) || !player.mayInteract(level, pos)) {
                blocked++;
            } else if (Blueprint.built(there, wanted)) {
                // A port in the place of a plain frame keeps its filter.
                if (!(there.getBlock() instanceof MachineBlock m) || m.proto.kind() != Kind.PORT || there.is(wanted.getBlock())) {
                    e.settings().apply(f, f.at(pos.asLong()), player.getInventory()::placeItemBackInInventory);
                    FactoryLevel.get(level).show(f.at(pos.asLong()));
                }
            } else if (!there.canBeReplaced() || !wanted.canSurvive(level, pos) || !level.isUnobstructed(wanted, pos, CollisionContext.empty())
                    || !Giants.fits(level, wanted, pos, player)) {
                blocked++;
            } else {
                ItemStack cost = Blueprint.cost(wanted);
                if (!player.isCreative() && count(player, cost.getItem()) < cost.getCount()) {
                    if (robots.reach(pos)) {
                        robots.build(pos, wanted, e.settings(), player);
                        ordered++;
                    } else {
                        missing.merge(cost.getItem(), cost.getCount(), Integer::sum);
                    }
                } else if (build(level, player, pos, wanted)) {
                    if (!player.isCreative()) take(player, cost);
                    e.settings().apply(f, f.at(pos.asLong()), player.getInventory()::placeItemBackInInventory);
                    FactoryLevel.get(level).show(f.at(pos.asLong()));
                    placed++;
                } else {
                    blocked++;
                }
            }
        }
        // Circuit wires, once both of their blocks are there. Robots may still have to build one of them.
        for (Blueprint.Wire w : b.wires()) {
            BlockPos a = origin.offset(b.turnedOffset(w.a())), c = origin.offset(b.turnedOffset(w.b()));
            FactoryLevel.get(level).circuitWire(a.asLong(), w.sides() & 1, c.asLong(), w.sides() >> 1 & 1, w.sides() >> 2 & 1);
        }
        // Cards come last, because a big machine has room for them only when it is complete.
        f.nets();
        for (Blueprint.Entry e : b.blocks()) {
            BlockPos pos = origin.offset(b.turnedOffset(e.offset()));
            boolean reach = !e.settings().cards().isEmpty() && robots.reach(pos), lacks[] = {false};
            e.settings().applyCards(f, f.at(pos.asLong()), (item, n) -> {
                int have = pay(player, item, n);
                lacks[0] |= have < n;
                if (have < n && !reach) missing.merge(item, n - have, Integer::sum);
                return have;
            });
            if (lacks[0] && reach) robots.fill(pos, e.settings(), player);
        }
        if (placed > 0) level.playSound(null, at, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1, 1);
        MutableComponent text = Component.translatable("message.ferroworks.blueprint.placed", placed);
        if (ordered > 0) text.append(Component.translatable("message.ferroworks.blueprint.ordered", ordered));
        if (blocked > 0) text.append(Component.translatable("message.ferroworks.blueprint.blocked", blocked));
        if (!missing.isEmpty()) {
            text.append(Component.translatable("message.ferroworks.blueprint.missing"));
            int shown = 0;
            for (Map.Entry<Item, Integer> m : missing.entrySet()) {
                if (shown == 3) {
                    text.append(", …");
                    break;
                }
                text.append(shown++ == 0 ? " " : ", ").append(m.getValue() + " × ").append(m.getKey().getDescription());
            }
        }
        player.displayClientMessage(text, true);
    }

    /** Places one block the way a player would, so that protection mods can forbid it. Nobody asks them without a player. */
    public static boolean build(ServerLevel level, Player player, BlockPos pos, BlockState wanted) {
        BlockSnapshot before = BlockSnapshot.create(level.dimension(), level, pos);
        BlockState s = Block.updateFromNeighbourShapes(wanted, level, pos);
        if (s.isAir() || !level.setBlock(pos, s, Block.UPDATE_ALL)) return false;
        if (player != null && EventHooks.onBlockPlace(player, before, Direction.UP)) {
            before.restore();
            return false;
        }
        return true;
    }

    /** Only plain items count. A named or filled one would lose what makes it special. */
    private static boolean plain(ItemStack s, Item item) {
        return s.is(item) && s.isComponentsPatchEmpty();
    }

    /** Takes up to this many items from a player and returns how many there were. In creative mode there is always enough. */
    public static int pay(Player p, Item item, int n) {
        if (p.isCreative()) return n;
        n = Math.min(n, count(p, item));
        take(p, new ItemStack(item, n));
        return n;
    }

    private static int count(Player p, Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (plain(s, item)) n += s.getCount();
        }
        return n;
    }

    private static void take(Player p, ItemStack cost) {
        int left = cost.getCount();
        for (int i = 0; left > 0 && i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!plain(s, cost.getItem())) continue;
            int n = Math.min(left, s.getCount());
            s.shrink(n);
            left -= n;
        }
        p.getInventory().setChanged();
    }

    public static MutableComponent holds(Blueprint b) {
        return Component.translatable("message.ferroworks.blueprint.holds", b.blocks().size(), b.size().getX(), b.size().getY(), b.size().getZ());
    }

    @Override
    public boolean isFoil(ItemStack s) {
        return !get(s).blocks().isEmpty();
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Blueprint b = get(s);
        String key = b.blocks().isEmpty() ? "help_copy" : "help_paste";
        if (!b.blocks().isEmpty()) {
            lines.add(holds(b).withStyle(ChatFormatting.BLUE));
        }
        lines.add(Component.translatable("message.ferroworks.blueprint." + key).withStyle(ChatFormatting.GRAY));
    }
}
