package ferroworks.mod.research;

import com.mojang.serialization.MapCodec;
import ferroworks.core.Research;
import ferroworks.mod.ClientHooks;
import ferroworks.mod.Content;
import ferroworks.mod.MachineRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/** A crafting table recipe that only works once its result is researched. */
public class ResearchedRecipe extends ShapedRecipe {
    private ResearchedRecipe(ShapedRecipe r) {
        super(r.getGroup(), r.category(), r.pattern, r.getResultItem(null), r.showNotification());
    }

    private static Research research(Level level) {
        return level instanceof ServerLevel s ? ResearchData.get(s.getServer()).research : ClientHooks.research.get();
    }

    public static boolean unlocked(Level level, Item item) {
        return research(level).unlocked(BuiltInRegistries.ITEM.getKey(item).toString());
    }

    /** For recipes of machines. */
    public static boolean unlocked(Level level, RecipeHolder<MachineRecipe> r) {
        return research(level).unlocked(r.id().toString()) && r.value().results().stream().allMatch(p -> unlocked(level, p.item()));
    }

    /** A technology that a recipe still waits for, or null. */
    public static Research.Tech needed(Level level, RecipeHolder<MachineRecipe> r) {
        Research research = research(level);
        Research.Tech t = research.needed(r.id().toString());
        for (MachineRecipe.Part p : r.value().results()) if (t == null) t = research.needed(BuiltInRegistries.ITEM.getKey(p.item()).toString());
        return t;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return super.matches(input, level) && unlocked(level, getResultItem(null).getItem());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return Content.RESEARCHED_SERIALIZER.get();
    }

    public static final class Serializer implements RecipeSerializer<ResearchedRecipe> {
        private static final MapCodec<ResearchedRecipe> CODEC = ShapedRecipe.Serializer.CODEC.xmap(ResearchedRecipe::new, r -> r);
        private static final StreamCodec<RegistryFriendlyByteBuf, ResearchedRecipe> STREAM =
                ShapedRecipe.Serializer.STREAM_CODEC.map(ResearchedRecipe::new, r -> r);

        @Override
        public MapCodec<ResearchedRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ResearchedRecipe> streamCodec() {
            return STREAM;
        }
    }
}
