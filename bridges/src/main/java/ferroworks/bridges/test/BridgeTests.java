package ferroworks.bridges.test;

import ferroworks.bridges.Bridges;
import ferroworks.mod.test.FactoryTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * All bridges, each next to its mod. Run with {@code ./gradlew :bridges:runGameTestServer}, and with {@code -Palone}
 * to see that nothing breaks without the other mods. Then every test passes at once.
 */
@GameTestHolder(Bridges.ID)
@PrefixGameTestTemplate(false)
public final class BridgeTests {
    private BridgeTests() {}

    private static final String ROOM = FactoryTests.ROOM;

    private static boolean without(GameTestHelper h, String mod) {
        if (ModList.get().isLoaded(mod)) return false;
        h.succeed();
        return true;
    }

    /** Places a block of another mod as if a player did. */
    static void theirs(GameTestHelper h, String id, int x, int y, int z) {
        Block b = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        BlockPos pos = h.absolutePos(new BlockPos(x, y, z));
        h.getLevel().setBlockAndUpdate(pos, b.defaultBlockState());
        BlockEntity e = h.getLevel().getBlockEntity(pos);
        if (e != null) e.applyComponentsFromItemStack(new ItemStack(b));
    }

    // ---- Applied Energistics 2 ----

    @GameTest(template = ROOM, timeoutTicks = 1200)
    public static void networkOrdersCircuits(GameTestHelper h) {
        if (!without(h, "ae2")) NetworkRuns.circuits(h);
    }

    @GameTest(template = ROOM, timeoutTicks = 1200)
    public static void networkOrdersAcid(GameTestHelper h) {
        if (!without(h, "ae2")) NetworkRuns.acid(h);
    }

    @GameTest(template = ROOM, timeoutTicks = 1200)
    public static void networkOrdersPlates(GameTestHelper h) {
        if (!without(h, "ae2")) NetworkRuns.plates(h);
    }

    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void networkLeavesTheRestAlone(GameTestHelper h) {
        if (!without(h, "ae2")) NetworkRuns.leavesTheRestAlone(h);
    }

    // ---- Mekanism ----

    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void steamRunsIntoTubes(GameTestHelper h) {
        if (!without(h, "mekanism")) TubeRuns.steamOut(h);
    }

    @GameTest(template = ROOM, timeoutTicks = 600)
    public static void acidRunsIntoPipes(GameTestHelper h) {
        if (!without(h, "mekanism")) TubeRuns.acidIn(h);
    }

    @GameTest(template = ROOM)
    public static void onlyWholeUnits(GameTestHelper h) {
        if (!without(h, "mekanism")) TubeRuns.wholeUnits(h);
    }

    @GameTest(template = ROOM)
    public static void uraniumRecipes(GameTestHelper h) {
        if (!without(h, "mekanism")) TubeRuns.recipes(h);
    }
}
