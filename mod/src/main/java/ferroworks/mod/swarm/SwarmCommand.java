package ferroworks.mod.swarm;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import ferroworks.core.swarm.Cell;
import ferroworks.core.swarm.Species;
import ferroworks.mod.FactoryLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** {@code /ferroworks attack <count>} and {@code /ferroworks evolution <percent>}, for operators who test their defences. */
public final class SwarmCommand {
    /** Blocks between the factory and the place where the attack starts. */
    private static final int AWAY = 60;

    private SwarmCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("ferroworks").requires(s -> s.hasPermission(2))
                .then(Commands.literal("attack").then(Commands.argument("count", IntegerArgumentType.integer(1, 200)).executes(c -> {
                    SwarmLevel swarm = FactoryLevel.get(c.getSource().getLevel()).swarm;
                    BlockPos at = BlockPos.containing(c.getSource().getPosition());
                    double angle = c.getSource().getLevel().random.nextDouble() * Math.PI * 2;
                    int count = IntegerArgumentType.getInteger(c, "count");
                    Species s = Species.pick(swarm.hive.evolution(), new java.util.Random());
                    if (swarm.hive.muster(at.getX() + (int) (Math.cos(angle) * AWAY), at.getZ() + (int) (Math.sin(angle) * AWAY), Cell.at(at.getX(), at.getZ()), s, count) == null) {
                        c.getSource().sendFailure(Component.translatable("message.ferroworks.attack.no_way"));
                        return 0;
                    }
                    c.getSource().sendSuccess(() -> Component.translatable("message.ferroworks.attack.sent", count), true);
                    return count;
                })))
                .then(Commands.literal("evolution").then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 100)).executes(c -> {
                    double p = DoubleArgumentType.getDouble(c, "percent");
                    FactoryLevel.get(c.getSource().getLevel()).swarm.hive.evolution(p / 100);
                    c.getSource().sendSuccess(() -> Component.translatable("message.ferroworks.meter.evolution", p), true);
                    return (int) p;
                }))));
    }
}
