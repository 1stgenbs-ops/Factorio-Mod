package ferroworks.mod.test;

import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.FieldManualItem;
import ferroworks.mod.compat.JeiLayout;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static ferroworks.mod.test.FactoryTests.ROOM;

/** The Field Manual, the JEI recipe layout and the short JEI info pages. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class ManualTests {
    private ManualTests() {}

    /** The manual is an item in the creative tab, with its name and every page's words. */
    @GameTest(template = ROOM)
    public static void fieldManualIsRegistered(GameTestHelper h) {
        h.assertTrue(BuiltInRegistries.ITEM.get(Ferroworks.id("field_manual")) instanceof FieldManualItem, "field manual item");
        h.assertTrue(Content.FIELD_MANUAL.get() instanceof FieldManualItem, "field manual holder");
        Language lang = Language.getInstance();
        h.assertTrue(lang.has("item.ferroworks.field_manual"), "name");
        for (String page : List.of("getting_started", "multiblocks", "reactor_core", "steam_turbines", "safety", "oil", "trains", "dimensions")) {
            for (int i = 1; i <= 3; i++) h.assertTrue(lang.has("manual.ferroworks." + page + "." + i), "caption " + page + " " + i);
        }
        for (String chapter : List.of("start", "multiblocks", "nuclear", "oil", "trains", "worlds")) {
            h.assertTrue(lang.has("manual.ferroworks.chapter." + chapter), "chapter " + chapter);
        }
        h.succeed();
    }

    /** One book and one iron gear make the manual. */
    @GameTest(template = ROOM)
    public static void fieldManualIsCrafted(GameTestHelper h) {
        ItemStack gear = new ItemStack(FactoryTests.ours("iron_gear"));
        CraftingInput input = CraftingInput.of(2, 1, List.of(new ItemStack(Items.BOOK), gear));
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel());
        h.assertTrue(recipe.isPresent(), "recipe");
        ItemStack out = recipe.get().value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(out.is(Content.FIELD_MANUAL.get()), "makes the manual, got " + out);
        h.succeed();
    }

    /** Recipes with up to four inputs keep one row; five to eight wrap into two rows inside the box. */
    @GameTest(template = ROOM)
    public static void jeiSlotsWrapIntoTwoRows(GameTestHelper h) {
        for (int count = 1; count <= 4; count++) {
            for (int i = 0; i < count; i++) {
                JeiLayout.Slot s = JeiLayout.input(i, count, true);
                h.assertTrue(s.y() == JeiLayout.CELL / 2, "single row centred " + count);
                h.assertTrue(s.x() >= 0 && s.x() + JeiLayout.CELL <= JeiLayout.INPUTS_W, "single row inside " + count);
            }
        }
        for (int count = 5; count <= 8; count++) {
            boolean second = false;
            for (int i = 0; i < count; i++) {
                JeiLayout.Slot s = JeiLayout.input(i, count, true);
                h.assertTrue(s.x() >= 0 && s.x() + JeiLayout.CELL <= JeiLayout.INPUTS_W, "wrapped input inside " + count + " slot " + i + " x " + s.x());
                h.assertTrue(s.y() == 0 || s.y() == JeiLayout.CELL, "wrapped row " + s.y());
                second |= s.y() == JeiLayout.CELL;
                for (int j = 0; j < i; j++) {
                    JeiLayout.Slot o = JeiLayout.input(j, count, true);
                    h.assertTrue(o.x() != s.x() || o.y() != s.y(), "slots overlap");
                }
            }
            h.assertTrue(second, "uses second row " + count);
        }
        // Outputs stay to the right of the arrow.
        JeiLayout.Slot out = JeiLayout.output(0, 1, true);
        h.assertTrue(out.x() >= JeiLayout.OUT && out.x() + JeiLayout.CELL <= JeiLayout.WIDTH, "output inside");
        // The text under the slots starts below the second row.
        h.assertTrue(JeiLayout.textY(true) >= 2 * JeiLayout.CELL, "text below row 2");
        h.assertTrue(JeiLayout.TALL >= JeiLayout.textY(true) + 21, "tall enough for both text lines");
        h.succeed();
    }

    /** JEI info pages stay short. */
    @GameTest(template = ROOM)
    public static void jeiInfoPagesAreShort(GameTestHelper h) {
        Language lang = Language.getInstance();
        for (String key : List.of("deposit", "ports", "circuit", "wrench", "railway", "rail_signal", "rocket_silo", "nether_outpost", "end_outpost")) {
            String full = "jei.ferroworks.info." + key;
            h.assertTrue(lang.has(full), "info " + key);
            String text = lang.getOrDefault(full);
            h.assertTrue(text.length() <= 200, "info " + key + " is " + text.length() + " characters");
        }
        h.succeed();
    }
}
