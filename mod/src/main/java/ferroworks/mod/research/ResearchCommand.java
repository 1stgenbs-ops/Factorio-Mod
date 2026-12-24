package ferroworks.mod.research;

import com.mojang.brigadier.CommandDispatcher;
import ferroworks.core.Research;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;

import java.util.List;

/** {@code /ferroworks research all} or {@code /ferroworks research <technology>}, for operators. */
public final class ResearchCommand {
    private ResearchCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("ferroworks").requires(s -> s.hasPermission(2)).then(Commands.literal("research")
                .then(Commands.literal("all").executes(c -> {
                    Research r = ResearchData.get(c.getSource().getServer()).research;
                    List<String> open = r.techs().stream().map(Research.Tech::name).filter(n -> !r.isDone(n)).toList();
                    open.forEach(r::finish);
                    return open.size();
                }))
                .then(Commands.argument("technology", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                ResearchData.get(c.getSource().getServer()).research.techs().stream().map(Research.Tech::name), b))
                        .executes(c -> {
                            Research r = ResearchData.get(c.getSource().getServer()).research;
                            String name = ResourceLocationArgument.getId(c, "technology").toString();
                            if (r.tech(name) == null) {
                                c.getSource().sendFailure(Component.translatable("message.ferroworks.research.unknown", name));
                                return 0;
                            }
                            r.finish(name);
                            return 1;
                        }))));
    }
}
