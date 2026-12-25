package ferroworks.mod.test;

import com.mojang.authlib.GameProfile;
import ferroworks.core.Research;
import ferroworks.mod.Compass;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Guide;
import ferroworks.mod.research.ResearchData;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static ferroworks.mod.test.FactoryTests.ROOM;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.ours;

/** What leads players from the first drill to the last research. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class GuideTests {
    private GuideTests() {}

    private static AdvancementHolder step(GameTestHelper h, String name) {
        return h.getLevel().getServer().getAdvancements().get(Ferroworks.id("guide/" + name));
    }

    private static boolean known(Component c) {
        return c.getContents() instanceof TranslatableContents t && Language.getInstance().has(t.getKey());
    }

    /** All steps are loaded, hang together and have words. */
    @GameTest(template = ROOM)
    public static void guideIsComplete(GameTestHelper h) {
        var all = h.getLevel().getServer().getAdvancements();
        List<AdvancementHolder> steps = all.getAllAdvancements().stream().filter(a -> a.id().getNamespace().equals(Ferroworks.ID) && a.id().getPath().startsWith("guide/")).toList();
        h.assertTrue(steps.size() >= 15, "only " + steps.size() + " steps");
        for (AdvancementHolder a : steps) {
            var show = a.value().display().orElseThrow();
            h.assertTrue(known(show.getTitle()) && known(show.getDescription()), "no words for " + a.id());
            ResourceLocation before = a.value().parent().orElse(null);
            h.assertTrue(before == null ? a.id().getPath().equals("guide/root") : all.get(before) != null, a.id() + " hangs on nothing");
        }
        for (Guide g : Guide.values()) h.assertTrue(step(h, g.name().toLowerCase(Locale.ROOT)) != null, "no step for " + g);
        h.succeed();
    }

    /** Placing a machine and what the factory reports both count. */
    @GameTest(template = ROOM)
    public static void stepsAreReached(GameTestHelper h) {
        // Fake players are never given advancements, and one that joins would need a client.
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "guided"), ClientInformation.createDefault());
        p.setGameMode(GameType.SURVIVAL);
        BlockPos floor = h.absolutePos(new BlockPos(3, 1, 3));
        h.getLevel().setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(floor.offset(2, 1, 0)));
        ItemStack drill = new ItemStack(ours("burner_drill"));
        p.setItemInHand(InteractionHand.MAIN_HAND, drill);
        p.gameMode.useItemOn(p, h.getLevel(), drill, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
        h.assertTrue(h.getLevel().getBlockState(floor.above()).is(Content.MACHINES.get("burner_drill")), "the drill stands");
        h.assertTrue(p.getAdvancements().getOrStartProgress(step(h, "burner_drill")).isDone(), "placing the drill is a step");
        h.assertFalse(Guide.BIG_MACHINE.reached(p), "no big machine yet");
        Guide.BIG_MACHINE.reach(p);
        h.assertTrue(Guide.BIG_MACHINE.reached(p), "now there is one");
        h.succeed();
    }

    /** A dead nest leaves experience and a few things behind. */
    @GameTest(template = ROOM, batch = "reward")
    public static void nestsLeaveSomethingBehind(GameTestHelper h) {
        BlockPos nest = h.absolutePos(new BlockPos(4, 2, 4));
        h.getLevel().setBlockAndUpdate(nest, Content.NEST.get().defaultBlockState());
        FactoryLevel.get(h.getLevel()).swarm.shootNest(nest, 1_000_000, null);
        AABB around = new AABB(nest).inflate(4);
        h.assertTrue(h.getLevel().getBlockState(nest).isAir(), "the nest is gone");
        h.assertTrue(!h.getLevel().getEntitiesOfClass(ExperienceOrb.class, around).isEmpty(), "experience");
        h.assertTrue(!h.getLevel().getEntitiesOfClass(ItemEntity.class, around).isEmpty(), "and items");
        h.succeed();
    }

    /** Endless technologies keep their level when the world is saved, and the harder turrets with it. */
    @GameTest(template = ROOM)
    public static void endlessResearchIsSaved(GameTestHelper h) {
        var server = h.getLevel().getServer();
        String name = "ferroworks:stronger_turrets";
        ResearchData a = ResearchData.load(server, new CompoundTag());
        Research.Tech t = a.research.tech(name);
        h.assertTrue(t != null && t.endless() && t.damage() > 0, "it is there");
        List<Research.Tech> before = a.research.before(name);
        h.assertTrue(before.size() > 5 && a.research.enqueueAll(name) && a.research.queue().size() == before.size() + 1, "one click queues all that comes before");
        for (Research.Tech b : before) a.research.finish(b.name());
        a.research.finish(name);
        a.research.finish(name);
        h.assertTrue(a.research.canQueue(name) && a.research.units(t) > 2 * t.units(), "the third level costs more");
        ResearchData b = ResearchData.load(server, a.save(new CompoundTag(), server.registryAccess()));
        h.assertTrue(b.research.level(name) == 2 && b.research.damageBonus() == 2 * t.damage(), "the same after loading");
        String mines = "ferroworks:richer_mines";
        for (Research.Tech c : b.research.before(mines)) b.research.finish(c.name());
        h.assertTrue(b.research.miningBonus() == 20, "two levels of mining productivity: " + b.research.miningBonus());
        b.research.finish(mines);
        b.research.finish(mines);
        h.assertTrue(b.research.miningBonus() == 40, "and it never ends: " + b.research.miningBonus());
        h.succeed();
    }

    @GameTest(template = ROOM)
    public static void directionsHaveNames(GameTestHelper h) {
        String[] names = {"north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"};
        int[][] ways = {{0, -9}, {9, -9}, {9, 1}, {9, 9}, {-1, 9}, {-9, 9}, {-9, 0}, {-9, -9}};
        for (int i = 0; i < 8; i++) {
            Component c = Compass.towards(ways[i][0], ways[i][1]);
            h.assertTrue(known(c) && ((TranslatableContents) c.getContents()).getKey().endsWith("." + names[i]), names[i] + " is " + c);
        }
        h.assertTrue(factory(h).labs().stream().allMatch(l -> l.strength() >= 0), "labs know how fast they are");
        h.succeed();
    }
}
