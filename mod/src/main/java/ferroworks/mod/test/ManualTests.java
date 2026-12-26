package ferroworks.mod.test;

import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.FieldManualItem;
import ferroworks.mod.ManualPages;
import ferroworks.mod.ManualScene;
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
        for (ManualPages.Page page : ManualPages.pages()) {
            for (String part : List.of("title", "head")) h.assertTrue(lang.has("manual.ferroworks." + page.id() + "." + part), "text " + page.id() + " " + part);
            for (int i = 1; i <= page.lines(); i++) {
                String key = "manual.ferroworks." + page.id() + "." + i;
                h.assertTrue(lang.has(key), "caption " + key);
                h.assertTrue(!lang.getOrDefault(key).isBlank() && lang.getOrDefault(key).length() <= 90, "short caption " + key);
            }
            h.assertTrue(!lang.getOrDefault("manual.ferroworks." + page.id() + ".title").isBlank(), "title " + page.id());
        }
        for (String key : List.of("contents", "contents.title", "contents.page", "view", "hint", "spin.on", "spin.off", "reset", "all", "flow", "keys", "used")) {
            h.assertTrue(lang.has("manual.ferroworks." + key), "label " + key);
        }
        for (String chapter : ManualPages.CHAPTERS) {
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

    /** Every page has a real 3D scene of valid blocks, key items, and layers that can be sliced. */
    @GameTest(template = ROOM)
    public static void manualPagesHave3dScenes(GameTestHelper h) {
        List<ManualPages.Page> pages = ManualPages.pages();
        h.assertTrue(pages.size() >= 16 && pages.size() <= 20, "sixteen to twenty chapters, got " + pages.size());
        // Every chapter of the game has its page, in the order a factory grows.
        List<String> order = List.of("drilling", "belts", "smelting", "steam_power", "solar", "assemblers", "modules", "oil", "multiblocks",
                "reactor_core", "steam_turbines", "safety", "robots", "trains", "circuits", "defence", "armour", "ruins", "outposts", "rocket_silo");
        h.assertTrue(pages.stream().map(ManualPages.Page::id).toList().equals(order), "chapter order " + pages.stream().map(ManualPages.Page::id).toList());
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ManualPages.Page page : pages) {
            h.assertTrue(ids.add(page.id()), "unique page " + page.id());
            Language lang = Language.getInstance();
            h.assertTrue(ManualPages.CHAPTERS.contains(page.chapter()), "chapter of " + page.id());
            h.assertTrue(lang.has("manual.ferroworks.chapter." + page.chapter()), "chapter name of " + page.id());
            Language words = lang;
            h.assertTrue(!words.getOrDefault("manual.ferroworks." + page.id() + ".head").isBlank(), "heading of " + page.id());
            h.assertTrue(page.lines() >= 3 && page.lines() <= 4, "three or four bullets on " + page.id());
            h.assertTrue(page.flow().size() <= (page.arrows() ? 7 : 8), "key items fit the strip of " + page.id());
            h.assertTrue(!page.flow().isEmpty(), "key items of " + page.id());
            for (net.minecraft.world.item.Item item : page.flow()) h.assertTrue(item != Items.AIR && !new ItemStack(item).isEmpty(), "key item of " + page.id());
            ManualScene scene = page.scene();
            h.assertTrue(!scene.isEmpty() && scene.cells().size() >= 5, "scene of " + page.id() + " has blocks");
            h.assertTrue(scene.layers() >= 2, "scene of " + page.id() + " has layers to slice, got " + scene.layers());
            java.util.Set<Long> seen = new java.util.HashSet<>();
            for (ManualScene.Cell c : scene.cells()) {
                h.assertTrue(!c.state().isAir(), "no air in " + page.id());
                h.assertTrue(BuiltInRegistries.BLOCK.getKey(c.state().getBlock()) != null, "registered block in " + page.id());
                h.assertTrue(scene.layer(c) >= 0 && scene.layer(c) < scene.layers(), "layer bounds in " + page.id());
                h.assertTrue(seen.add(net.minecraft.core.BlockPos.asLong(c.x(), c.y(), c.z())), "one block per cell in " + page.id());
            }
            h.assertTrue(!scene.used().isEmpty(), "blocks used list of " + page.id());
            int sum = 0;
            for (ManualScene.Used u : scene.used()) sum += u.count();
            h.assertTrue(sum <= scene.cells().size() && sum > 0, "legend counts of " + page.id());
        }
        // The reactor and the silo are sliceable multiblocks with their inner parts.
        ManualScene reactor = pages.stream().filter(p -> p.id().equals("reactor_core")).findFirst().orElseThrow().scene();
        h.assertTrue(reactor.layers() == 10 && reactor.sizeX() == 7, "reactor is 7 wide and 10 tall, got " + reactor.sizeX() + "x" + reactor.layers());
        h.assertTrue(reactor.used().stream().anyMatch(u -> u.icon().is(FactoryTests.ours("fuel_channel"))), "reactor shows fuel channels");
        h.assertTrue(reactor.used().stream().anyMatch(u -> u.icon().is(FactoryTests.ours("control_rod"))), "reactor shows control rods");
        ManualScene silo = pages.stream().filter(p -> p.id().equals("rocket_silo")).findFirst().orElseThrow().scene();
        h.assertTrue(silo.used().stream().anyMatch(u -> u.icon().is(FactoryTests.ours("rocket_silo"))), "silo controller");
        h.assertTrue(silo.sizeX() >= 5 && silo.layers() >= 4, "silo is 5 wide and 4 tall");
        h.succeed();
    }

    /** The table of contents is split into spreads of eight cards, and together they show every chapter once, in order. */
    @GameTest(template = ROOM)
    public static void manualContentsArePaginated(GameTestHelper h) {
        int n = ManualPages.pages().size();
        int spreads = ManualPages.tocSpreads();
        h.assertTrue(ManualPages.TOC_PER_SPREAD == 8, "eight cards a spread");
        h.assertTrue(spreads == (n + 7) / 8 && spreads >= 2, "spreads " + spreads + " for " + n + " chapters");
        Language lang = Language.getInstance();
        h.assertTrue(lang.getOrDefault("manual.ferroworks.contents.page").contains("%s"), "contents title shows the spread");
        java.util.List<Integer> seen = new java.util.ArrayList<>();
        for (int spread = 0; spread < spreads; spread++) {
            int start = spread * ManualPages.TOC_PER_SPREAD, end = Math.min(n, start + ManualPages.TOC_PER_SPREAD);
            h.assertTrue(end > start && end - start <= ManualPages.TOC_PER_SPREAD, "spread " + spread + " holds 1 to 8 cards");
            for (int i = start; i < end; i++) {
                h.assertTrue(ManualPages.tocSpreadOf(i) == spread, "chapter " + i + " is on spread " + spread);
                seen.add(i);
            }
        }
        h.assertTrue(seen.size() == n, "every chapter is on the contents, got " + seen.size() + " of " + n);
        for (int i = 0; i < n; i++) h.assertTrue(seen.get(i) == i, "contents keep the chapter order at " + i);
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
