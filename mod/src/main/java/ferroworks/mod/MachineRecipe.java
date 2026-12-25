package ferroworks.mod;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.core.Catalog;
import ferroworks.core.Recipe;
import ferroworks.core.Stack;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

/**
 * A recipe for machines, from {@code data/<pack>/recipe}. Times are in seconds at crafting speed 1.
 *
 * @param part true for parts of other things, which productivity cards help with
 */
public record MachineRecipe(String category, float seconds, List<Part> ingredients, List<Fluid> fluids, List<Part> results,
                            List<Fluid> fluidResults, boolean part)
        implements net.minecraft.world.item.crafting.Recipe<SingleRecipeInput> {

    /**
     * An amount of one item, or of any item with a tag. Results are always one item.
     *
     * @param chance only for results: how often it comes out, up to 1
     */
    public record Part(Either<TagKey<Item>, Item> what, int count, float chance) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.mapEither(TagKey.codec(Registries.ITEM).fieldOf("tag"), BuiltInRegistries.ITEM.byNameCodec().fieldOf("item"))
                        .forGetter(Part::what),
                ExtraCodecs.POSITIVE_INT.optionalFieldOf("count", 1).forGetter(Part::count),
                Codec.floatRange(0.001F, 1).optionalFieldOf("chance", 1F).forGetter(Part::chance)).apply(i, Part::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Part> STREAM = StreamCodec.composite(
                ByteBufCodecs.either(ResourceLocation.STREAM_CODEC.map(id -> TagKey.create(Registries.ITEM, id), TagKey::location),
                        ByteBufCodecs.registry(Registries.ITEM)), Part::what,
                ByteBufCodecs.VAR_INT, Part::count, ByteBufCodecs.FLOAT, Part::chance, Part::new);

        /** All items that will do, the one that stands for the others first: ours, then vanilla, then by name. */
        public List<Item> items() {
            return what.map(tag -> BuiltInRegistries.ITEM.getTag(tag).stream().flatMap(HolderSet::stream).map(Holder::value)
                    .sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey, Comparator.comparingInt((ResourceLocation id) ->
                                    id.getNamespace().equals(Ferroworks.ID) ? 0 : id.getNamespace().equals("minecraft") ? 1 : 2)
                            .thenComparing(Comparator.naturalOrder())))
                    .toList(), List::of);
        }

        /** The item to show, or air when the tag is empty. */
        public Item item() {
            List<Item> all = items();
            return all.isEmpty() ? Items.AIR : all.get(0);
        }

        public boolean test(ItemStack s) {
            return what.map(s::is, s::is);
        }

        Stack toCore(Catalog c) {
            List<Item> all = items();
            int main = Content.id(c, all.get(0));
            for (Item other : all.subList(1, all.size())) c.standsFor(Content.id(c, other), main);
            return new Stack(main, count);
        }

        private int thousandths() {
            return Math.max(1, Math.round(chance * 1000));
        }

        /** Such as "0.7%", or empty when it always comes out. */
        public String percent() {
            return chance == 1 ? "" : thousandths() % 10 == 0 ? thousandths() / 10 + "%" : thousandths() / 10.0 + "%";
        }

        public ItemStack stack() {
            return new ItemStack(item(), count);
        }
    }

    /** An amount of one of the {@link Content#FLUIDS}. */
    public record Fluid(String name, int amount) {
        static final Codec<Fluid> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.validate(n -> Content.FLUIDS.contains(n) ? DataResult.success(n) : DataResult.error(() -> "Unknown fluid " + n))
                        .fieldOf("fluid").forGetter(Fluid::name),
                Codec.intRange(1, 200).fieldOf("amount").forGetter(Fluid::amount)).apply(i, Fluid::new));
        static final StreamCodec<ByteBuf, Fluid> STREAM = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Fluid::name, ByteBufCodecs.VAR_INT, Fluid::amount, Fluid::new);

        Stack toCore(Catalog c) {
            return new Stack(c.fluids.id(name), amount);
        }

        public Component title() {
            return title(name);
        }

        public static Component title(String fluid) {
            return Component.translatable("fluid.ferroworks." + fluid);
        }
    }

    /** False when an ingredient belongs to a mod that is not there. */
    public boolean usable() {
        return ingredients.stream().noneMatch(p -> p.item() == Items.AIR);
    }

    /** Energy in one furnace tick of vanilla fuel. Coal burns 1,600 ticks and holds 4 MJ. */
    private static final long JOULES_PER_BURN_TICK = 2_500;

    /** Fills a catalog with the recipes and fuels of the loaded datapacks. */
    public static void load(Catalog c, RecipeManager recipes) {
        c.clearData();
        recipes.getAllRecipesFor(Content.RECIPE_TYPE.get()).stream()
                .filter(h -> h.value().usable()).sorted(Comparator.comparing(RecipeHolder::id))
                .forEach(h -> c.add(h.value().toCore(c, h.id().toString())));
        smelting(c, recipes);
        for (Item item : BuiltInRegistries.ITEM) {
            int ticks = new ItemStack(item).getBurnTime(null);
            // Buckets would have to give the empty bucket back.
            if (ticks > 0 && !item.hasCraftingRemainingItem()) c.fuel(Content.id(c, item), ticks * JOULES_PER_BURN_TICK);
        }
    }

    /** The category of furnaces, and how long they take for what an ordinary furnace does in one tick. As fast as a plate. */
    public static final String SMELTING = "smelting";
    private static final int MS_PER_COOKING_TICK = 16;

    /**
     * Whatever an ordinary furnace smelts, ours smelt too, such as sand, food and the ores of other mods. Our own recipes
     * come first where both know an item. Each item gets a recipe of its own, so that it does not turn into another one.
     */
    private static void smelting(Catalog c, RecipeManager recipes) {
        recipes.getAllRecipesFor(RecipeType.SMELTING).stream().sorted(Comparator.comparing(RecipeHolder::id)).forEach(h -> {
            ItemStack made = h.value().getResultItem(net.minecraft.core.RegistryAccess.EMPTY);
            if (made.isEmpty() || !made.isComponentsPatchEmpty()) return;
            for (ItemStack s : h.value().getIngredients().get(0).getItems()) {
                int item = Content.id(c, s.getItem());
                if (!s.isComponentsPatchEmpty() || !c.startingWith(SMELTING, c.main(item)).isEmpty()) continue;
                c.add(new Recipe(h.id() + "/" + BuiltInRegistries.ITEM.getKey(s.getItem()).toString().replace(':', '/'), SMELTING,
                        Math.max(1, h.value().getCookingTime() * MS_PER_COOKING_TICK),
                        new Stack[]{new Stack(c.main(item), 1)}, new Stack[]{new Stack(Content.id(c, made.getItem()), made.getCount())}));
            }
        });
    }

    private Recipe toCore(Catalog c, String name) {
        return new Recipe(name, category, Math.max(1, Math.round(seconds * 1000)),
                ingredients.stream().map(p -> p.toCore(c)).toArray(Stack[]::new),
                results.stream().map(p -> p.toCore(c)).toArray(Stack[]::new),
                fluids.stream().map(p -> p.toCore(c)).toArray(Stack[]::new), fluidResults.stream().map(p -> p.toCore(c)).toArray(Stack[]::new), part,
                results.stream().allMatch(p -> p.chance == 1) ? new int[0] : results.stream().mapToInt(Part::thousandths).toArray());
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
        return results.isEmpty() ? ItemStack.EMPTY : results.get(0).stack();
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
        private static final MapCodec<MachineRecipe> CODEC = RecordCodecBuilder.<MachineRecipe>mapCodec(i -> i.group(
                Codec.STRING.fieldOf("category").forGetter(MachineRecipe::category),
                Codec.floatRange(0.001F, 100_000).fieldOf("seconds").forGetter(MachineRecipe::seconds),
                Part.CODEC.listOf().optionalFieldOf("ingredients", List.of()).forGetter(MachineRecipe::ingredients),
                Fluid.CODEC.listOf().optionalFieldOf("fluids", List.of()).forGetter(MachineRecipe::fluids),
                Part.CODEC.listOf().optionalFieldOf("results", List.of()).forGetter(MachineRecipe::results),
                Fluid.CODEC.listOf().optionalFieldOf("fluid_results", List.of()).forGetter(MachineRecipe::fluidResults),
                Codec.BOOL.optionalFieldOf("part", false).forGetter(MachineRecipe::part)
        ).apply(i, MachineRecipe::new)).validate(r -> r.ingredients.isEmpty() && r.fluids.isEmpty() || r.results.isEmpty() && r.fluidResults.isEmpty()
                ? DataResult.error(() -> "A machine recipe needs something that goes in and something that comes out") : DataResult.success(r));
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Part>> PARTS = Part.STREAM.apply(ByteBufCodecs.list());
        private static final StreamCodec<ByteBuf, List<Fluid>> FLUIDS = Fluid.STREAM.apply(ByteBufCodecs.list());
        private static final StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> STREAM = StreamCodec.of((b, r) -> {
            b.writeUtf(r.category);
            b.writeFloat(r.seconds);
            PARTS.encode(b, r.ingredients);
            FLUIDS.encode(b, r.fluids);
            PARTS.encode(b, r.results);
            FLUIDS.encode(b, r.fluidResults);
            b.writeBoolean(r.part);
        }, b -> new MachineRecipe(b.readUtf(), b.readFloat(), PARTS.decode(b), FLUIDS.decode(b), PARTS.decode(b), FLUIDS.decode(b), b.readBoolean()));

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
