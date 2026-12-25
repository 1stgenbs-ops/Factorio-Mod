package ferroworks.mod.client;

import ferroworks.core.Pos;
import ferroworks.core.gear.Gear;
import ferroworks.core.gear.Train;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/**
 * Turns trains of gears and draws them. Each client does this on its own, because nothing in the factory depends on it: it
 * sees which machines run and where there is a redstone signal.
 */
final class GearRenderer {
    private GearRenderer() {}

    /** How far the wheel at the machine turns in each tick, and the most for any wheel, in radians. */
    private static final double SPEED = 0.07, MOST = 0.3;
    private static final int BRONZE = 0xD29A4C, IRON = 0x8A9098, DARK = 0x5A6068, WHITE = 0xFFFFFF;
    /** How far teeth stick out from the circle on which two wheels meet, and how far the gaps go in. */
    private static final float OUT = 0.1F, IN = 0.13F;

    /** @param now counts the ticks */
    static void tick(ClientFactory c, Level level, long now) {
        if (level == null) return;
        for (Train t : c.factory().trains()) {
            // Looking around takes longer than turning.
            Double wanted = c.drives.get(t);
            if (wanted == null || (now + t.hashCode()) % 10 == 0) c.drives.put(t, wanted = t.stuck() ? 0 : drive(c, level, t));
            t.tick(wanted);
        }
        if (now % 200 == 0) c.drives.keySet().retainAll(c.factory().trains());
    }

    /** The speed that this train shall have. The first machine that turns it decides. */
    private static double drive(ClientFactory c, Level level, Train t) {
        double most = 0;
        Gear driven = null;
        for (Gear g : t.gears()) {
            most = Math.max(most, Math.abs(g.ratio()));
            if (driven == null && isDriven(c, level, g)) driven = g;
        }
        if (driven == null) return 0;
        double speed = SPEED / Math.abs(driven.ratio());
        return Math.min(speed, MOST / most) * Math.signum(driven.ratio());
    }

    /** True with a running machine at one end of the axle, or with a redstone signal. */
    private static boolean isDriven(ClientFactory c, Level level, Gear g) {
        BlockPos pos = BlockPos.of(g.pos);
        if (!level.isLoaded(pos)) return false;
        if (level.hasNeighborSignal(pos)) return true;
        Direction axis = MachineBlock.direction(g.axis());
        return runs(c, level, pos.relative(axis)) || runs(c, level, pos.relative(axis, -1));
    }

    private static boolean runs(ClientFactory c, Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!(s.getBlock() instanceof MachineBlock)) return false;
        if (s.hasProperty(MachineBlock.ACTIVE) && s.getValue(MachineBlock.ACTIVE)) return true;
        var body = c.formedAt(pos.asLong());
        BigLook look = body == null ? null : c.big.get(body.control.pos);
        return look != null && look.power(0) > 0.05F;
    }

    static void draw(FactoryRenderer r, Gear g) {
        Train t = g.train();
        if (t == null) return;
        Boxes b = new Boxes(r);
        b.light = r.light(g.pos);
        // Local coordinates go around with those of the core: the axle is the third one.
        Matrix4f at = b.at;
        float x = (float) (Pos.x(g.pos) + 0.5 - r.cx), y = (float) (Pos.y(g.pos) + 0.5 - r.cy), z = (float) (Pos.z(g.pos) + 0.5 - r.cz);
        switch (g.axis()) {
            case EAST -> at.set(0, 1, 0, 0, 0, 0, 1, 0, 1, 0, 0, 0, x, y, z, 1);
            case UP -> at.set(0, 0, 1, 0, 1, 0, 0, 0, 0, 1, 0, 0, x, y, z, 1);
            default -> at.translation(x, y, z);
        }
        double train = t.angle - t.speed * r.rest;
        at.rotateZ((float) (g.angle(train) % (2 * Math.PI)));
        TextureAtlasSprite steel = FactoryRenderer.atlas("block/giant_steel"), bronze = FactoryRenderer.atlas("block/gear_bronze");
        Matrix4f base = new Matrix4f(at);
        b.with(DARK, steel).box(-0.11F, -0.11F, -0.5F, 0.11F, 0.11F, 0.5F);
        at.rotateZ(Mth.PI / 4);
        b.box(-0.109F, -0.109F, -0.499F, 0.109F, 0.109F, 0.499F);
        int teeth = g.teeth();
        if (teeth > 0) wheel(b, base, teeth, steel, bronze);
        r.tint = WHITE;
    }

    private static void wheel(Boxes b, Matrix4f base, int teeth, TextureAtlasSprite steel, TextureAtlasSprite bronze) {
        float pitch = (float) Gear.radius(teeth), root = pitch - IN, tip = pitch + OUT;
        b.with(BRONZE, bronze);
        for (int i = 0; i < teeth; i++) {
            b.at.set(base).rotateZ(Mth.TWO_PI * i / teeth);
            // Wide at the foot and narrow at the tip.
            b.box(root - 0.04F, -0.115F, -0.14F, pitch, 0.115F, 0.14F).box(pitch, -0.075F, -0.135F, tip, 0.075F, 0.135F);
        }
        if (teeth <= 8) {
            // A plate with eight sides.
            for (int i = 0; i < 4; i++) {
                b.at.set(base).rotateZ(Mth.PI * i / 4);
                float half = root * 0.4142F, thick = 0.16F + i * 0.002F;
                b.box(-root, -half, -thick, root, half, thick);
            }
            hub(b, base, 0.2F, 0.24F, steel);
            return;
        }
        int parts = teeth / 2;
        float half = root * (float) Math.tan(Math.PI / parts), ring = teeth > 24 ? 0.28F : 0.24F;
        for (int i = 0; i < parts; i++) {
            b.at.set(base).rotateZ(Mth.TWO_PI * (i + 0.5F) / parts);
            float thick = 0.16F + i % 2 * 0.002F;
            b.box(root - ring, -half, -thick, root, half, thick);
        }
        int spokes = teeth > 24 ? 3 : 2;
        b.with(IRON, steel);
        for (int i = 0; i < spokes; i++) {
            b.at.set(base).rotateZ(Mth.PI * i / spokes);
            float thick = 0.09F + i * 0.002F, long_ = root - ring + 0.02F;
            b.box(-long_, -0.13F, -thick, long_, 0.13F, thick);
        }
        hub(b, base, teeth > 24 ? 0.42F : 0.32F, 0.22F, steel);
    }

    private static void hub(Boxes b, Matrix4f base, float half, float thick, TextureAtlasSprite steel) {
        b.with(IRON, steel);
        b.at.set(base);
        b.box(-half, -half, -thick, half, half, thick);
        b.at.rotateZ(Mth.PI / 4);
        b.box(-half, -half, -thick - 0.002F, half, half, thick + 0.002F);
    }
}
