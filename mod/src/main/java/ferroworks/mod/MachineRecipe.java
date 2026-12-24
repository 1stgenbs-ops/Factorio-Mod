package ferroworks.mod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.core.Catalog;
import ferroworks.core.Recipe;
import ferroworks.core.Stack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

/** A recipe for machines, from {@code data/<pack>/recipe}. Times are in seconds at crafting speed 1. */
public record MachineRecipe(String category, float seconds, List<Part> ingredients, List<Part> results)
        implements net.minecraft.world.item.crafting.Recipe<SingleRecipeInput> {

    public record Part(Item item, int count) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Part::item),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(Part::count)).apply(i, Part::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Part> STREAM = StreamCodec.composite(
                ByteBufCodecs.registry(Registries.ITEM), Part::item, ByteBufCodecs.VAR_INT, Part::count, Part::new);

        Stack toCore(Catalog c) {
            return new Stack(Content.id(c, item), count);
        }

        public ItemStack stack() {
            return new ItemStack(item, count);
        }
    }

    /** Energy in one furnace tick of vanilla fuel. Coal burns 1,600 ticks and holds 4 MJ. */
    private static final long JOULES_PER_BURN_TICK = 2_500;

    /** Fills a catalog with the recipes and fuels of the loaded datapacks. */
    public static void load(Catalog c, RecipeManager recipes) {
        c.clearData();
        recipes.getAllRecipesFor(Content.RECIPE_TYPE.get()).stream()
                .sorted(Comparator.comparing(RecipeHolder::id))
                .forEach(h -> c.add(h.value().toCore(c, h.id().toString())));
        for (Item item : BuiltInRegistries.ITEM) {
            int ticks = new ItemStack(item).getBurnTime(null);
            // Buckets would have to give the empty bucket back.
            if (ticks > 0 && !item.hasCraftingRemainingItem()) c.fuel(Content.id(c, item), ticks * JOULES_PER_BURN_TICK);
        }
    }

    private Recipe toCore(Catalog c, String name) {
        return new Recipe(name, category, Math.max(1, Math.round(seconds * 1000)),
                ingredients.stream().map(p -> p.toCore(c)).toArray(Stack[]::new),
                results.stream().map(p -> p.toCore(c)).toArray(Stack[]::new));
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return getResultItem(registries).copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return results.get(0).stack();
    }

    /** Keeps the recipe out of the vanilla recipe book. */
    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return Content.RECIPE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return Content.RECIPE_TYPE.get();
    }

    public static final class Serializer implements RecipeSerializer<MachineRecipe> {
        private static final MapCodec<MachineRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("category").forGetter(MachineRecipe::category),
                Codec.floatRange(0.001F, 100_000).fieldOf("seconds").forGetter(MachineRecipe::seconds),
                ExtraCodecs.nonEmptyList(Part.CODEC.listOf()).fieldOf("ingredients").forGetter(MachineRecipe::ingredients),
                ExtraCodecs.nonEmptyList(Part.CODEC.listOf()).fieldOf("results").forGetter(MachineRecipe::results)
        ).apply(i, MachineRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> STREAM = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, MachineRecipe::category,
                ByteBufCodecs.FLOAT, MachineRecipe::seconds,
                Part.STREAM.apply(ByteBufCodecs.list()), MachineRecipe::ingredients,
                Part.STREAM.apply(ByteBufCodecs.list()), MachineRecipe::results,
                MachineRecipe::new);

        @Override
        public MapCodec<MachineRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() {
            return STREAM;
        }
    }
}
