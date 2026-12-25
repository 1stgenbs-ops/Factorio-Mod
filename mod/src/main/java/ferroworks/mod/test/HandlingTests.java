package ferroworks.mod.test;

import ferroworks.core.node.Crafter;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.MachineRecipe;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** What players do with machines: make them, feed them, turn them, replace them and read how they are doing. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class HandlingTests {
    private HandlingTests() {}

    /** Whatever can be made at a crafting table costs the same in an assembler. */
    @GameTest(template = ROOM)
    public static void assemblersCostTheSameAsHands(GameTestHelper h) {
        var recipes = h.getLevel().getRecipeManager();
        List<RecipeHolder<MachineRecipe>> made = recipes.getAllRecipesFor(Content.RECIPE_TYPE.get());
        int checked = 0;
        for (var hand : recipes.getAllRecipesFor(RecipeType.CRAFTING)) {
            ItemStack result = hand.value().getResultItem(h.getLevel().registryAccess());
            if (!hand.id().getNamespace().equals(Ferroworks.ID) || !BuiltInRegistries.ITEM.getKey(result.getItem()).getNamespace().equals(Ferroworks.ID)) continue;
            // Turns something back into what it was made of.
            if (hand.id().getPath().contains("_from_")) continue;
            MachineRecipe same = made.stream().map(RecipeHolder::value).filter(r -> r.category().equals("crafting")
                    && r.results().size() == 1 && r.results().get(0).item() == result.getItem()).findFirst().orElse(null);
            h.assertTrue(same != null, "no assembler makes " + result);
            int out = same.results().get(0).count(), all = 0;
            for (MachineRecipe.Part p : same.ingredients()) {
                int n = 0;
                for (Ingredient i : hand.value().getIngredients()) if (!i.isEmpty() && p.test(i.getItems()[0])) n++;
                h.assertTrue(n * out == p.count() * result.getCount(), result + " takes " + n + " " + p.item() + " by hand, but " + p.count() + " for " + out);
                all += n;
            }
            h.assertTrue(all == hand.value().getIngredients().stream().filter(i -> !i.isEmpty()).count(), result + " needs something else by hand");
            checked++;
        }
        h.assertTrue(checked > 30, "only " + checked + " recipes");
        h.succeed();
    }

    /** Our furnaces also do what those of Minecraft do, and burn logs when they are cold. */
    @GameTest(template = ROOM, timeoutTicks = 300)
    public static void furnacesSmeltOrdinaryThings(GameTestHelper h) {
        Crafter sand = (Crafter) put(h, "stone_furnace", 1, 2, 1, Direction.NORTH), logs = (Crafter) put(h, "stone_furnace", 3, 2, 1, Direction.NORTH);
        give(h, sand, Items.COAL, 1);
        give(h, sand, Items.SAND, 2);
        give(h, logs, Items.OAK_LOG, 1);
        h.assertTrue(logs.burner.count == 1 && logs.recipe() == null, "a cold furnace burns logs");
        give(h, logs, Items.OAK_LOG, 1);
        h.assertTrue(logs.burner.count == 1 && logs.inputCount(0) == 1, "with fuel they are smelted");
        h.assertTrue(logs.accepts(id(h, Items.DIRT)) == 0, "dirt is nothing for a furnace");
        h.assertTrue(factory(h).catalog.startingWith("smelting", id(h, Items.RAW_IRON)).get(0).out()[0].item() == id(h, ours("iron_plate")), "iron becomes plates, not ingots");
        h.succeedWhen(() -> {
            h.assertTrue(sand.recipe() != null && sand.outputCount(0) == 2 && sand.recipe().out()[0].item() == id(h, Items.GLASS), "no glass yet");
            h.assertTrue(logs.outputCount(0) == 1 && logs.recipe().out()[0].item() == id(h, Items.CHARCOAL), "no charcoal yet");
        });
    }
}
