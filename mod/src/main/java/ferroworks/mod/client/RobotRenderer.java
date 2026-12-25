package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ferroworks.core.Pos;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Roboport;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.block.MachineItem;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.net.Packets;
import ferroworks.mod.robot.PlannerItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.Map;

/** Draws robots in the air, what construction robots have been told to do, and how far roboports reach. */
final class RobotRenderer {
    private RobotRenderer() {}

    /** From this far on a robot is only a body with flat rotors. */
    private static final double FINE = 28;
    /** Orders are shown up to this far, and no more of them at once. */
    private static final int ORDER_RANGE = 56, MAX_SHOWN = 1500;
    private static final float ARM = 0.2F, SPIN = 1.9F, SIZE = 0.8F;

    // The axes of the robot that is drawn at the moment, and where it is.
    private static float x, y, z, fx, fy, fz, rx, rz, ux, uy, uz;

    private record Look(TextureAtlasSprite top, TextureAtlasSprite side, TextureAtlasSprite arm, TextureAtlasSprite blade, TextureAtlasSprite lamp) {
        static Look of(String name) {
            return new Look(FactoryRenderer.atlas("block/" + name + "_top"), FactoryRenderer.atlas("block/" + name + "_side"),
                    FactoryRenderer.atlas("block/robot_limb"), FactoryRenderer.atlas("block/robot_blade"), FactoryRenderer.atlas("block/" + name + "_lamp"));
        }
    }

    // ---- Robots ----

    static void render(FactoryRenderer r, Frustum view) {
        Map<Long, ClientFactory.Bot> all = ClientFactory.INSTANCE.robots;
        if (all.isEmpty()) return;
        Look logistic = Look.of("logistic_robot"), construction = Look.of("construction_robot");
        TextureAtlasSprite spark = FactoryRenderer.atlas("block/tracer");
        double now = ClientFactory.INSTANCE.ticks + 1 - r.rest;
        double[] at = new double[3], soon = new double[3];
        for (ClientFactory.Bot b : all.values()) {
            b.flight.at(now, at);
            // Robots hang in the air, and each one a little differently.
            double bob = Math.sin((now + b.info.id() * 37 % 200) * 0.09) * 0.04;
            at[1] += bob;
            if (!view.isVisible(AABB.ofSize(new Vec3(at[0], at[1], at[2]), 1.2, 1.2, 1.2))) continue;
            b.flight.at(now + 1, soon);
            aim(b, soon[0] - at[0], soon[2] - at[2]);
            x = (float) (at[0] - r.cx);
            y = (float) (at[1] - r.cy);
            z = (float) (at[2] - r.cz);
            float far = x * x + y * y + z * z;
            int light = LevelRenderer.getLightColor(r.level, BlockPos.containing(at[0], at[1], at[2]));
            robot(r, b, b.info.builder() ? construction : logistic, far < FINE * FINE, (float) now, light);
            if (b.info.load() != 0) r.carried(b.info.load(), x, y - 0.27F, z, light);
            if (b.info.charging() && now >= b.flight.end()) charge(r, b, spark, now);
        }
    }

    /** Turns towards where it flies, and leans forward the faster it is. */
    private static void aim(ClientFactory.Bot b, double dx, double dz) {
        double speed = Math.sqrt(dx * dx + dz * dz);
        if (speed > 0.005) {
            float to = (float) Mth.atan2(dz, dx), turn = Mth.wrapDegrees((to - b.yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            b.yaw += turn * 0.2F;
        }
        float lean = (float) Math.min(0.35, speed * 1.1), flat = Mth.cos(lean);
        fx = Mth.cos(b.yaw) * flat;
        fz = Mth.sin(b.yaw) * flat;
        fy = -Mth.sin(lean);
        rx = -Mth.sin(b.yaw);
        rz = Mth.cos(b.yaw);
        // Upwards is what is left: sideways times forward.
        ux = -rz * fy;
        uy = rz * fx - rx * fz;
        uz = rx * fy;
        if (uy < 0) {
            ux = -ux;
            uy = -uy;
            uz = -uz;
        }
    }

    /** A corner of the robot, counted from its middle: forward, up and to the right. */
    private static void corner(FactoryRenderer r, float f, float u, float s, float tu, float tv, int light, float shade) {
        f *= SIZE;
        u *= SIZE;
        s *= SIZE;
        r.vertex(x + fx * f + ux * u + rx * s, y + fy * f + uy * u, z + fz * f + uz * u + rz * s, tu, tv, light, shade);
    }

    /** A box along the axes of the robot. Each face shows a whole picture. */
    private static void box(FactoryRenderer r, float f0, float u0, float s0, float f1, float u1, float s1, TextureAtlasSprite top, TextureAtlasSprite side, int light) {
        float a = top.getU0(), b = top.getU1(), c = top.getV0(), d = top.getV1();
        corner(r, f1, u1, s0, a, c, light, 1);
        corner(r, f0, u1, s0, a, d, light, 1);
        corner(r, f0, u1, s1, b, d, light, 1);
        corner(r, f1, u1, s1, b, c, light, 1);
        corner(r, f0, u0, s0, a, d, light, 0.5F);
        corner(r, f1, u0, s0, a, c, light, 0.5F);
        corner(r, f1, u0, s1, b, c, light, 0.5F);
        corner(r, f0, u0, s1, b, d, light, 0.5F);
        a = side.getU0();
        b = side.getU1();
        c = side.getV0();
        d = side.getV1();
        // Front, back, left and right.
        corner(r, f1, u1, s1, a, c, light, 0.85F);
        corner(r, f1, u0, s1, a, d, light, 0.85F);
        corner(r, f1, u0, s0, b, d, light, 0.85F);
        corner(r, f1, u1, s0, b, c, light, 0.85F);
        corner(r, f0, u1, s0, a, c, light, 0.7F);
        corner(r, f0, u0, s0, a, d, light, 0.7F);
        corner(r, f0, u0, s1, b, d, light, 0.7F);
        corner(r, f0, u1, s1, b, c, light, 0.7F);
        corner(r, f1, u1, s0, a, c, light, 0.75F);
        corner(r, f1, u0, s0, a, d, light, 0.75F);
        corner(r, f0, u0, s0, b, d, light, 0.75F);
        corner(r, f0, u1, s0, b, c, light, 0.75F);
        corner(r, f0, u1, s1, a, c, light, 0.75F);
        corner(r, f0, u0, s1, a, d, light, 0.75F);
        corner(r, f1, u0, s1, b, d, light, 0.75F);
        corner(r, f1, u1, s1, b, c, light, 0.75F);
    }

    private static void robot(FactoryRenderer r, ClientFactory.Bot b, Look l, boolean fine, float now, int light) {
        boolean builder = b.info.builder();
        // The hull, with a flatter deck above it.
        box(r, -0.19F, -0.07F, -0.12F, 0.19F, 0.06F, 0.12F, l.top, l.side, light);
        if (fine) {
            box(r, -0.12F, 0.06F, -0.075F, 0.1F, 0.1F, 0.075F, l.arm, l.arm, light);
            // A lamp at the front, bright while it has something to do.
            box(r, 0.19F, -0.03F, -0.07F, 0.205F, 0.02F, 0.07F, l.lamp, l.lamp, LightTexture.FULL_BRIGHT);
        }
        for (int i = 0; i < 4; i++) {
            float f = (i < 2 ? 1 : -1) * ARM, s = (i % 2 == 0 ? 1 : -1) * ARM;
            if (fine) {
                // The arm goes out from a corner of the hull, with a motor at its end.
                box(r, Math.min(f * 0.55F, f), -0.005F, Math.min(s * 0.45F, s), Math.max(f * 0.55F, f), 0.025F, Math.max(s * 0.45F, s), l.arm, l.arm, light);
                box(r, f - 0.03F, -0.03F, s - 0.03F, f + 0.03F, 0.07F, s + 0.03F, l.arm, l.arm, light);
                blades(r, l.blade, f, 0.08F, s, (now * (i % 3 == 0 ? SPIN : -SPIN) + i * 0.7F) % Mth.TWO_PI, light);
            } else {
                blades(r, l.blade, f, 0.08F, s, 0, light);
            }
        }
        if (!fine) return;
        if (builder) {
            // An arm with a tool that reaches forward and down.
            float work = b.info.load() == 0 && now >= b.flight.end() && !b.info.charging() ? Mth.sin(now * 0.8F) * 0.03F : 0;
            box(r, 0.08F, -0.15F, -0.02F, 0.12F, -0.07F, 0.02F, l.arm, l.arm, light);
            box(r, 0.09F, -0.18F + work, -0.015F, 0.26F, -0.15F + work, 0.015F, l.arm, l.arm, light);
            box(r, 0.24F, -0.23F + work, -0.02F, 0.27F, -0.15F + work, 0.02F, l.lamp, l.lamp, light);
        } else {
            // Two clamps that hold what it carries.
            for (int s = -1; s <= 1; s += 2) {
                box(r, -0.05F, -0.2F, s * 0.1F - 0.012F, 0.05F, -0.07F, s * 0.1F + 0.012F, l.arm, l.arm, light);
                box(r, -0.05F, -0.22F, s * 0.08F - 0.025F, 0.05F, -0.2F, s * 0.08F + 0.025F, l.lamp, l.lamp, light);
            }
        }
    }

    /** A rotor seen from above and from below. */
    private static void blades(FactoryRenderer r, TextureAtlasSprite t, float f, float u, float s, float angle, int light) {
        float a = Mth.cos(angle) * 0.17F, b = Mth.sin(angle) * 0.17F, u0 = t.getU0(), u1 = t.getU1(), v0 = t.getV0(), v1 = t.getV1();
        corner(r, f + a, u, s + b, u0, v0, light, 1);
        corner(r, f - b, u, s + a, u0, v1, light, 1);
        corner(r, f - a, u, s - b, u1, v1, light, 1);
        corner(r, f + b, u, s - a, u1, v0, light, 1);
        corner(r, f + b, u, s - a, u1, v0, light, 0.6F);
        corner(r, f - a, u, s - b, u1, v1, light, 0.6F);
        corner(r, f - b, u, s + a, u0, v1, light, 0.6F);
        corner(r, f + a, u, s + b, u0, v0, light, 0.6F);
    }

    /** A thin flicker down to the pad. */
    private static void charge(FactoryRenderer r, ClientFactory.Bot b, TextureAtlasSprite spark, double now) {
        long step = (long) (now / 2) * 31 + b.info.id() * 17;
        if (step % 5 == 0) return;
        float dx = (step * 7 % 11 - 5) * 0.012F, dz = (step * 13 % 11 - 5) * 0.012F, down = (float) (b.flight.y1() - Math.floor(b.flight.y1() - 0.05)), half = y - down * 0.45F;
        r.beam(x, y - 0.08F, z, x + dx, half, z + dz, 0.012F, spark, LightTexture.FULL_BRIGHT);
        r.beam(x + dx, half, z + dz, x, y - down, z, 0.012F, spark, LightTexture.FULL_BRIGHT);
    }

    // ---- Orders ----

    /** See-through blocks for what will be built, and frames around what will be taken away or replaced. */
    static void orders(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ClientFactory.INSTANCE.orders.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer plain = buffers.getBuffer(RenderType.translucentMovingBlock());
        PoseStack pose = new PoseStack();
        int shown = 0;
        for (Map<Long, Packets.Orders.Info> chunk : ClientFactory.INSTANCE.orders.values()) {
            for (Packets.Orders.Info i : chunk.values()) {
                if (i.kind() != Order.Kind.BUILD || !near(i.pos(), cam) || !e.getFrustum().isVisible(new AABB(BlockPos.of(i.pos())))) continue;
                if (shown++ >= MAX_SHOWN) break;
                pose.pushPose();
                pose.translate(Pos.x(i.pos()) - cam.x, Pos.y(i.pos()) - cam.y, Pos.z(i.pos()) - cam.z);
                VertexConsumer tinted = new BlueprintPreview.Tint(plain, true);
                mc.getBlockRenderer().renderSingleBlock(i.state(), pose, type -> tinted, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        buffers.endBatch(RenderType.translucentMovingBlock());
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (Map<Long, Packets.Orders.Info> chunk : ClientFactory.INSTANCE.orders.values()) {
            for (Packets.Orders.Info i : chunk.values()) {
                if (i.kind() == Order.Kind.BUILD || !near(i.pos(), cam) || !e.getFrustum().isVisible(new AABB(BlockPos.of(i.pos())))) continue;
                if (shown++ >= MAX_SHOWN) break;
                mark(pose, lines, BlockPos.of(i.pos()), cam, i.kind() == Order.Kind.REMOVE);
            }
        }
        buffers.endBatch(RenderType.lines());
    }

    private static boolean near(long pos, Vec3 cam) {
        return Mth.square(Pos.x(pos) - cam.x) + Mth.square(Pos.y(pos) - cam.y) + Mth.square(Pos.z(pos) - cam.z) < ORDER_RANGE * ORDER_RANGE;
    }

    /** A red frame with a cross on every side for what goes, a green one with an arrow for what gets better. */
    private static void mark(PoseStack pose, VertexConsumer lines, BlockPos pos, Vec3 cam, boolean away) {
        double d = 0.012, x0 = pos.getX() - cam.x - d, y0 = pos.getY() - cam.y - d, z0 = pos.getZ() - cam.z - d, size = 1 + 2 * d;
        float red = away ? 1 : 0.35F, green = away ? 0.2F : 1, blue = away ? 0.15F : 0.45F;
        LevelRenderer.renderLineBox(lines, x0, y0, z0, x0 + size, y0 + size, z0 + size, red, green, blue, 0.9F);
        // Strokes on each of the four sides and the top, in parts of its width and height.
        double[][] strokes = away ? new double[][] {{0.2, 0.2, 0.8, 0.8}, {0.2, 0.8, 0.8, 0.2}} : new double[][] {{0.5, 0.2, 0.5, 0.8}, {0.5, 0.8, 0.25, 0.55}, {0.5, 0.8, 0.75, 0.55}};
        for (int side = 0; side < 5; side++) {
            for (double[] s : strokes) {
                double[] a = on(side, s[0], s[1]), b = on(side, s[2], s[3]);
                line(pose, lines, x0 + a[0] * size, y0 + a[1] * size, z0 + a[2] * size, x0 + b[0] * size, y0 + b[1] * size, z0 + b[2] * size, red, green, blue);
            }
        }
    }

    private static double[] on(int side, double along, double up) {
        return switch (side) {
            case 0 -> new double[] {along, up, 0};
            case 1 -> new double[] {along, up, 1};
            case 2 -> new double[] {0, up, along};
            case 3 -> new double[] {1, up, along};
            default -> new double[] {along, 1, up};
        };
    }

    private static void line(PoseStack pose, VertexConsumer to, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b) {
        Vec3 way = new Vec3(x1 - x0, y1 - y0, z1 - z0).normalize();
        PoseStack.Pose p = pose.last();
        to.addVertex(p, (float) x0, (float) y0, (float) z0).setColor(r, g, b, 0.9F).setNormal(p, (float) way.x, (float) way.y, (float) way.z);
        to.addVertex(p, (float) x1, (float) y1, (float) z1).setColor(r, g, b, 0.9F).setNormal(p, (float) way.x, (float) way.y, (float) way.z);
    }

    // ---- Areas ----

    /** Height of the borders above and below the eyes of the player. */
    private static final float HIGH = 9;
    private static final int LOGISTIC = 0xFFB030, BUILDING = 0x6FE070;

    /** While a roboport, a logistic chest or a planner is in the hand, or a roboport is looked at, borders show where robots go. */
    static void areas(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        boolean carries = false, builds = false;
        BlockPos next = null;
        int reach = 0, supply = 0;
        for (ItemStack s : new ItemStack[] {mc.player.getMainHandItem(), mc.player.getOffhandItem()}) {
            builds |= s.getItem() instanceof PlannerItem;
            if (!(s.getItem() instanceof MachineItem m)) continue;
            carries |= NodeMenu.isLogistic(m.proto());
            if (m.proto().kind() != ferroworks.core.Proto.Kind.ROBOPORT) continue;
            carries = builds = true;
            reach = m.proto().reach();
            supply = m.proto().supply();
            if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                next = mc.level.getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
            }
        }
        Roboport seen = !carries && !builds && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && ClientFactory.INSTANCE.factory().at(hit.getBlockPos().asLong()) instanceof Roboport p ? p : null;
        if (!carries && !builds && seen == null) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        Vec3 cam = e.getCamera().getPosition();
        for (Roboport p : ClientFactory.INSTANCE.roboports) {
            if (seen != null && seen != p) continue;
            BlockPos at = BlockPos.of(p.pos);
            if (carries || seen != null) border(out, cam, at, p.proto.reach(), LOGISTIC, 70);
            if (builds || seen != null) border(out, cam, at, p.proto.supply(), BUILDING, 60);
        }
        if (next != null) {
            border(out, cam, next, reach, LOGISTIC, 130);
            border(out, cam, next, supply, BUILDING, 110);
        }
        buffers.endBatch(RenderType.debugQuads());
    }

    /** Four curtains around an area. They fade out upwards and downwards. */
    private static void border(VertexConsumer out, Vec3 cam, BlockPos at, int reach, int color, int alpha) {
        float x0 = (float) (at.getX() - reach - cam.x), z0 = (float) (at.getZ() - reach - cam.z), x1 = x0 + 2 * reach + 1, z1 = z0 + 2 * reach + 1;
        curtain(out, x0, z0, x1, z0, color, alpha);
        curtain(out, x1, z0, x1, z1, color, alpha);
        curtain(out, x1, z1, x0, z1, color, alpha);
        curtain(out, x0, z1, x0, z0, color, alpha);
    }

    private static void curtain(VertexConsumer out, float x0, float z0, float x1, float z1, int color, int alpha) {
        for (int half = -1; half <= 1; half += 2) {
            out.addVertex(x0, -1.5F, z0).setColor(alpha << 24 | color);
            out.addVertex(x1, -1.5F, z1).setColor(alpha << 24 | color);
            out.addVertex(x1, -1.5F + half * HIGH, z1).setColor(color);
            out.addVertex(x0, -1.5F + half * HIGH, z0).setColor(color);
        }
    }
}
