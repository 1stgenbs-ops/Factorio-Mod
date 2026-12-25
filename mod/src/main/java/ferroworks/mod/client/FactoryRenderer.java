package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import ferroworks.core.Factory;
import ferroworks.core.Pos;
import ferroworks.core.belt.Belt;
import ferroworks.core.belt.Belts;
import ferroworks.core.belt.Lane;
import ferroworks.core.belt.Line;
import ferroworks.core.fluid.Pumpjack;
import ferroworks.core.node.BeltNode;
import ferroworks.core.node.Inserter;
import ferroworks.core.node.Node;
import ferroworks.core.node.Pole;
import ferroworks.core.node.Turret;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws what moves: items on belts, inserter arms and wires. Everything goes into one buffer with the texture
 * of the block atlas, so the number of draw calls does not grow with the factory.
 */
final class FactoryRenderer {
    static final FactoryRenderer INSTANCE = new FactoryRenderer();

    private static final double ITEM_RANGE = 64, ARM_RANGE = 48, WIRE_RANGE = 96;
    private static final float BELT_TOP = 3 / 16F + 0.01F, LANE = 0.22F, ITEM = 0.14F, SHOULDER = 0.45F, WIRE_HEIGHT = 0.95F;
    /** Just above the hood of a splitter, and how far the arrows are from its middle. */
    private static final float HOOD = 0.5F + 0.01F, MARK = 0.32F;

    private final Int2ObjectMap<TextureAtlasSprite> sprites = new Int2ObjectOpenHashMap<>();
    private BakedModel lastMissing;
    private VertexConsumer out;
    Level level;
    double cx, cy, cz;
    /** How much of the current tick is still to come. */
    float rest;
    /** The colour of everything that is drawn next. */
    int tint = 0xFFFFFF, alpha = 255;
    /** Items drawn in the last frame and the time it took, for measuring. */
    int items;
    long nanos;

    // Where the last call of along() ended up.
    private float ax, ay, az;

    void render(RenderLevelStageEvent e) {
        long t0 = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        level = mc.level;
        if (level == null) return;
        BakedModel missing = mc.getModelManager().getMissingModel();
        if (missing != lastMissing) {
            // Resources were reloaded.
            sprites.clear();
            lastMissing = missing;
        }
        Vec3 cam = e.getCamera().getPosition();
        cx = cam.x;
        cy = cam.y;
        cz = cam.z;
        rest = 1 - e.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.cutout();
        out = buffers.getBuffer(type);
        Factory f = ClientFactory.INSTANCE.factory();
        Frustum view = e.getFrustum();
        items = 0;
        for (Line line : f.belts.lines()) belt(line, view);
        TextureAtlasSprite metal = atlas("block/arm"), wire = atlas("block/wire");
        for (Inserter i : ClientFactory.INSTANCE.inserters) if (visible(i.pos, 2, ARM_RANGE, view)) arm(i, metal);
        TextureAtlasSprite in = atlas("block/splitter_in"), away = atlas("block/splitter_out");
        for (BeltNode b : ClientFactory.INSTANCE.splitters) if (visible(b.pos, 1.5, ARM_RANGE, view)) splitter(b, in, away);
        for (Turret t : ClientFactory.INSTANCE.turrets) if (visible(t.pos, 2, WIRE_RANGE, view)) turret(t, metal);
        for (Pumpjack p : ClientFactory.INSTANCE.pumpjacks) if (visible(p.pos, 3, WIRE_RANGE, view)) pumpjack(p, metal);
        BigRenderer.render(this, view);
        f.nets();
        for (Node n : f.nodes()) if (n instanceof Pole p) wires(p, wire, view);
        buffers.endBatch(type);
        // What one can see through comes last.
        type = RenderType.translucentMovingBlock();
        out = buffers.getBuffer(type);
        BigRenderer.renderClear(this, view);
        buffers.endBatch(type);
        out = null;
        nanos = System.nanoTime() - t0;
    }

    static TextureAtlasSprite atlas(String path) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(Ferroworks.id(path));
    }

    private TextureAtlasSprite sprite(int item) {
        TextureAtlasSprite s = sprites.get(item);
        if (s == null) {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.byId(item));
            s = Minecraft.getInstance().getItemRenderer().getModel(stack, level, null, 0).getParticleIcon();
            sprites.put(item, s);
        }
        return s;
    }

    private boolean visible(long pos, double size, double range, Frustum view) {
        double x = Pos.x(pos) + 0.5, y = Pos.y(pos) + 0.5, z = Pos.z(pos) + 0.5;
        if (Mth.square(x - cx) + Mth.square(y - cy) + Mth.square(z - cz) > range * range) return false;
        return view.isVisible(AABB.ofSize(new Vec3(x, y, z), size, size, size));
    }

    int light(long pos) {
        return LevelRenderer.getLightColor(level, BlockPos.of(pos));
    }

    // ---- Belts ----

    private void belt(Line line, Frustum view) {
        for (int l = 0; l < 2; l++) {
            Lane lane = line.lanes[l];
            int n = lane.size();
            if (n == 0) continue;
            float side = l == 0 ? -LANE : LANE;
            float behind = line.speed * rest;
            int dist = 0, t = -1, light = 0;
            Belt tile = null;
            boolean seen = false;
            for (int i = 0; i < n; i++) {
                dist += i == 0 ? lane.gap(0) : lane.gap(i) + Belts.SPACING;
                while (t < 0 || dist >= tile.start() + tile.length() && t + 1 < line.tileCount()) {
                    tile = line.tile(++t);
                    seen = visible(tile.pos, 1.5, ITEM_RANGE, view);
                    if (seen) light = light(tile.pos);
                }
                if (!seen) continue;
                // 0 at the exit of the block, 1 at its entrance.
                float at = (dist - tile.visibleStart() + (i >= lane.movingFrom() ? behind : 0)) / Belts.TILE;
                if (tile.kind == Belt.Kind.ENTRY && at < 0.5F || tile.kind == Belt.Kind.EXIT && at > 0.5F) continue;
                along(tile, side, at);
                item(sprite(lane.item(i)), light);
            }
        }
    }

    /** Finds the place of an item on a belt block and leaves it in ax, ay and az. */
    private void along(Belt b, float side, float at) {
        float dx = b.dir.dx, dz = b.dir.dz;
        float forward = 0.5F - at, right = side, up = 0;
        if (b.kind == Belt.Kind.PLAIN && b.ins().size() == 1 && b.ins().get(0).dir != b.dir && at <= 1) {
            // A quarter circle around the inner corner. The belt behind comes from the side.
            float turn = b.ins().get(0).dir == b.dir.left() ? 1 : -1;
            float radius = 0.5F - turn * side, angle = at * Mth.HALF_PI;
            forward = 0.5F - radius * Mth.sin(angle);
            right = turn * (0.5F - radius * Mth.cos(angle));
        } else if (b.kind == Belt.Kind.PLAIN) {
            if (b.out() != null && Pos.y(b.out().pos) > Pos.y(b.pos)) up = 1 - at;
            else for (Belt in : b.ins()) if (Pos.y(in.pos) > Pos.y(b.pos)) up = at;
        }
        // Right of a direction (dx, dz) is (-dz, dx).
        ax = (float) (Pos.x(b.pos) - cx) + 0.5F + dx * forward - dz * right;
        ay = (float) (Pos.y(b.pos) - cy) + BELT_TOP + up;
        az = (float) (Pos.z(b.pos) - cz) + 0.5F + dz * forward + dx * right;
    }

    /** An item lying flat, always the same way up. */
    private void item(TextureAtlasSprite s, int light) {
        items++;
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        vertex(ax - ITEM, ay, az - ITEM, u0, v0, light, 1);
        vertex(ax - ITEM, ay, az + ITEM, u0, v1, light, 1);
        vertex(ax + ITEM, ay, az + ITEM, u1, v1, light, 1);
        vertex(ax + ITEM, ay, az - ITEM, u1, v0, light, 1);
    }

    void vertex(float x, float y, float z, float u, float v, int light, float shade) {
        int r = (int) ((tint >> 16 & 255) * shade), g = (int) ((tint >> 8 & 255) * shade), b = (int) ((tint & 255) * shade);
        out.addVertex(x, y, z, alpha << 24 | r << 16 | g << 8 | b, u, v, OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
    }

    /** On the hood of half a splitter: its filter in the middle, and arrows for the output and the input that go first. */
    private void splitter(BeltNode b, TextureAtlasSprite in, TextureAtlasSprite away) {
        int first = b.belt.first();
        if (b.filter() == 0 && first == 0) return;
        int light = light(Pos.add(b.pos, 0, 1, 0));
        float x = (float) (Pos.x(b.pos) - cx) + 0.5F, z = (float) (Pos.z(b.pos) - cz) + 0.5F, dx = b.dir.dx, dz = b.dir.dz;
        ay = (float) (Pos.y(b.pos) - cy) + HOOD;
        ax = x;
        az = z;
        if (b.filter() != 0) item(sprite(b.filter()), light);
        if ((first & Belt.FIRST_OUT) != 0) arrow(x + dz * MARK, z - dx * MARK, dx, dz, away, light);
        if ((first & Belt.FIRST_IN) != 0) arrow(x - dz * MARK, z + dx * MARK, dx, dz, in, light);
    }

    /** An item lying flat in the middle of this place, half as wide as this. */
    void flat(int item, float x, float y, float z, float half, int light) {
        TextureAtlasSprite s = sprite(item);
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        vertex(x - half, y, z - half, u0, v0, light, 1);
        vertex(x - half, y, z + half, u0, v1, light, 1);
        vertex(x + half, y, z + half, u1, v1, light, 1);
        vertex(x + half, y, z - half, u1, v0, light, 1);
    }

    /** A picture lying flat whose top points in the direction (dx, dz). */
    private void arrow(float x, float z, float dx, float dz, TextureAtlasSprite s, int light) {
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1(), fx = dx * ITEM, fz = dz * ITEM;
        vertex(x + fx + fz, ay, z + fz - fx, u0, v0, light, 1);
        vertex(x - fx + fz, ay, z - fz - fx, u0, v1, light, 1);
        vertex(x - fx - fz, ay, z - fz + fx, u1, v1, light, 1);
        vertex(x + fx - fz, ay, z + fz + fx, u1, v0, light, 1);
    }

    // ---- Inserters ----

    private void arm(Inserter i, TextureAtlasSprite metal) {
        int light = light(i.pos);
        float phase = i.phase();
        boolean moves = i.held() != 0 && phase < Inserter.HALF || i.held() == 0 && phase != 0;
        if (moves) phase += i.proto.speed() * (1 - rest);
        // From behind over the right side to the front, and back the same way.
        float angle = phase / Inserter.HALF * Mth.PI;
        if (phase > Inserter.HALF) angle = Mth.TWO_PI - angle;
        float back = Mth.cos(angle), right = Mth.sin(angle), dx = i.dir.dx, dz = i.dir.dz;
        float ux = -dx * back - dz * right, uz = -dz * back + dx * right;
        float x = (float) (Pos.x(i.pos) - cx) + 0.5F, y = (float) (Pos.y(i.pos) - cy), z = (float) (Pos.z(i.pos) - cz) + 0.5F;
        float reach = i.proto.reach();
        beam(x, y + SHOULDER, z, x + ux * reach * 0.55F, y + 0.75F, z + uz * reach * 0.55F, 0.05F, metal, light);
        beam(x + ux * reach * 0.55F, y + 0.75F, z + uz * reach * 0.55F, x + ux * reach, y + 0.36F, z + uz * reach, 0.04F, metal, light);
        if (i.held() != 0) {
            ax = x + ux * reach;
            ay = y + 0.3F;
            az = z + uz * reach;
            item(sprite(i.held()), light);
        }
    }

    /** A square bar between two points. */
    void beam(float x0, float y0, float z0, float x1, float y1, float z1, float half, TextureAtlasSprite s, int light) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, flat = Mth.sqrt(dx * dx + dz * dz), len = Mth.sqrt(flat * flat + dy * dy);
        if (len < 1E-4F) return;
        // Sideways and upwards as seen along the bar.
        float sx = flat < 1E-4F ? half : -dz / flat * half, sz = flat < 1E-4F ? 0 : dx / flat * half;
        float ux = flat < 1E-4F ? 0 : -dx * dy / (flat * len) * half, uy = flat / len * half,
                uz = flat < 1E-4F ? half : -dz * dy / (flat * len) * half;
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        for (int k = 0; k < 4; k++) {
            float a = k == 0 || k == 3 ? 1 : -1, b = k < 2 ? 1 : -1;
            // Corner k and corner k + 1, going around the bar.
            float ox = sx * a + ux * b, oy = uy * b, oz = sz * a + uz * b;
            float a2 = k == 3 || k == 2 ? 1 : -1, b2 = k == 0 || k == 3 ? 1 : -1;
            float px = sx * a2 + ux * b2, py = uy * b2, pz = sz * a2 + uz * b2;
            float shade = k == 0 ? 1 : k == 2 ? 0.55F : 0.75F;
            vertex(x0 + ox, y0 + oy, z0 + oz, u0, v0, light, shade);
            vertex(x0 + px, y0 + py, z0 + pz, u1, v0, light, shade);
            vertex(x1 + px, y1 + py, z1 + pz, u1, v1, light, shade);
            vertex(x1 + ox, y1 + oy, z1 + oz, u0, v1, light, shade);
        }
    }

    // ---- Turrets ----

    /** Two barrels that point at the enemy, and a short flash of light while it fires. */
    private void turret(Turret t, TextureAtlasSprite metal) {
        ClientFactory.Aim a = ClientFactory.INSTANCE.aims.get(t);
        float dx = t.dir.dx, dy = 0, dz = t.dir.dz, far = 0;
        double x0 = Pos.x(t.pos) + 0.5, y0 = Pos.y(t.pos) + 0.72, z0 = Pos.z(t.pos) + 0.5;
        if (a != null) {
            Entity e = a.entity == 0 ? null : level.getEntity(a.entity);
            Vec3 at = e == null ? a.at : e.getPosition(1 - rest).add(0, e.getBbHeight() / 2, 0);
            Vec3 way = at.subtract(x0, y0, z0);
            far = (float) way.length();
            way = way.normalize();
            dx = (float) way.x;
            dy = (float) way.y;
            dz = (float) way.z;
        }
        int light = light(t.pos);
        float x = (float) (x0 - cx), y = (float) (y0 - cy), z = (float) (z0 - cz), flat = Math.max(1E-3F, Mth.sqrt(dx * dx + dz * dz));
        beam(x - dx * 0.3F, y - dy * 0.3F, z - dz * 0.3F, x + dx * 0.3F, y + dy * 0.3F, z + dz * 0.3F, 0.2F, metal, light);
        for (int side = -1; side <= 1; side += 2) {
            float sx = x - dz / flat * 0.1F * side, sz = z + dx / flat * 0.1F * side;
            beam(sx, y, sz, sx + dx * 0.85F, y + dy * 0.85F, sz + dz * 0.85F, 0.05F, metal, light);
            long age = a == null ? 99 : ClientFactory.INSTANCE.ticks - a.shot;
            if (age > 4 || (ClientFactory.INSTANCE.ticks + (side > 0 ? 1 : 0)) % 2 == 0) continue;
            float from = 1 + (ClientFactory.INSTANCE.ticks * 3 + 1 - rest) % 4 / 4 * Math.max(0, far - 3), to = Math.min(far, from + 2);
            beam(sx + dx * from, y + dy * from, sz + dz * from, sx + dx * to, y + dy * to, sz + dz * to, 0.02F, atlas("block/tracer"), LightTexture.FULL_BRIGHT);
        }
    }

    // ---- Pumpjacks ----

    /** The beam nods while the machine works, once in each cycle, and pulls the rod up and down. */
    private void pumpjack(Pumpjack p, TextureAtlasSprite metal) {
        BlockState s = level.getBlockState(BlockPos.of(p.pos));
        boolean on = s.hasProperty(MachineBlock.ACTIVE) && s.getValue(MachineBlock.ACTIVE);
        float nod = on ? Mth.sin((ClientFactory.INSTANCE.ticks % 20 + 1 - rest) / 20 * Mth.TWO_PI) * 0.2F : -0.15F;
        float x = (float) (Pos.x(p.pos) - cx) + 0.5F, y = (float) (Pos.y(p.pos) - cy) + 1.25F, z = (float) (Pos.z(p.pos) - cz) + 0.5F;
        float dx = p.dir.dx, dz = p.dir.dz;
        int light = light(Pos.add(p.pos, 0, 1, 0));
        beam(x - dx * 0.5F, y - nod, z - dz * 0.5F, x + dx * 0.55F, y + nod, z + dz * 0.55F, 0.07F, metal, light);
        beam(x + dx * 0.55F, y + nod + 0.12F, z + dz * 0.55F, x + dx * 0.45F, y + nod - 0.2F, z + dz * 0.45F, 0.1F, metal, light);
        beam(x + dx * 0.46F, y + nod - 0.15F, z + dz * 0.46F, x + dx * 0.46F, y - 1, z + dz * 0.46F, 0.025F, metal, light);
        beam(x - dx * 0.5F, y - nod, z - dz * 0.5F, x - dx * 0.35F, y - 0.75F, z - dz * 0.35F, 0.04F, metal, light);
    }

    // ---- Wires ----

    private void wires(Pole p, TextureAtlasSprite s, Frustum view) {
        for (Pole q : p.wires) {
            // Each wire is in the lists of both ends.
            if (p.id > q.id || !visible(p.pos, p.proto.reach() / 2.0, WIRE_RANGE, view)) continue;
            float x0 = (float) (Pos.x(p.pos) - cx) + 0.5F, y0 = (float) (Pos.y(p.pos) - cy) + WIRE_HEIGHT, z0 = (float) (Pos.z(p.pos) - cz) + 0.5F;
            float dx = Pos.x(q.pos) - Pos.x(p.pos), dy = Pos.y(q.pos) - Pos.y(p.pos), dz = Pos.z(q.pos) - Pos.z(p.pos);
            float sag = 0.03F * Mth.sqrt(dx * dx + dz * dz);
            int light = light(p.pos), parts = 6;
            float lx = x0, ly = y0, lz = z0;
            for (int i = 1; i <= parts; i++) {
                float t = (float) i / parts, x = x0 + dx * t, y = y0 + dy * t - sag * 4 * t * (1 - t), z = z0 + dz * t;
                beam(lx, ly, lz, x, y, z, 0.015F, s, light);
                lx = x;
                ly = y;
                lz = z;
            }
        }
    }
}
