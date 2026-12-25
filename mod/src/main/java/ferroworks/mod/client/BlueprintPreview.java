package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Shows the area that is being copied, or a see-through copy of what a click would build. */
final class BlueprintPreview {
    private BlueprintPreview() {}

    /** Larger blueprints only show as many blocks as this, to keep the game smooth. */
    private static final int MAX_SHOWN = 1500;

    static ItemStack held(Player p) {
        return p.getMainHandItem().getItem() instanceof BlueprintItem ? p.getMainHandItem()
                : p.getOffhandItem().getItem() instanceof BlueprintItem ? p.getOffhandItem() : ItemStack.EMPTY;
    }

    static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ItemStack stack = held(mc.player);
        if (stack.isEmpty()) return;
        BlockHitResult hit = BlueprintItem.aim(mc.player, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (hit.getType() == HitResult.Type.MISS) return;
        Blueprint b = BlueprintItem.get(stack);
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (b.equals(Blueprint.EMPTY) && Blueprint.needsPlan(mc.level, hit.getBlockPos())) {
            Blueprint plan = Blueprint.plan(mc.level, hit.getBlockPos());
            copy(mc.level, buffers, cam, plan, plan.origin(Blueprint.planTarget(mc.level, hit.getBlockPos())));
            for (BlockPos at : Blueprint.obstacles(mc.level, hit.getBlockPos())) outline(buffers, cam, at, at.offset(1, 1, 1), false);
        } else if (b.blocks().isEmpty()) {
            BlockPos a = b.corner().orElse(hit.getBlockPos()), c = hit.getBlockPos();
            outline(buffers, cam, BlockPos.min(a, c), BlockPos.max(a, c).offset(1, 1, 1), Blueprint.fits(a, c));
        } else {
            copy(mc.level, buffers, cam, b, b.origin(BlueprintItem.target(mc.level, hit.getBlockPos(), hit.getDirection())));
        }
        buffers.endBatch();
    }

    private static void copy(Level level, MultiBufferSource buffers, Vec3 cam, Blueprint b, BlockPos origin) {
        PoseStack pose = new PoseStack();
        boolean clear = true;
        int shown = 0;
        VertexConsumer plain = buffers.getBuffer(RenderType.translucentMovingBlock());
        for (Blueprint.Entry entry : b.blocks()) {
            BlockPos pos = origin.offset(b.turnedOffset(entry.offset()));
            BlockState wanted = entry.state().rotate(level, pos, b.rotation()), there = level.getBlockState(pos);
            if (Blueprint.built(there, wanted)) continue;
            boolean free = there.canBeReplaced();
            clear &= free;
            if (shown++ >= MAX_SHOWN) continue;
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            // A little larger, so that a blocked copy shows around what is in the way.
            pose.translate(0.5, 0.5, 0.5);
            pose.scale(1.002F, 1.002F, 1.002F);
            pose.translate(-0.5, -0.5, -0.5);
            VertexConsumer tinted = new Tint(plain, free);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(wanted, pose, type -> tinted,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        Vec3i size = b.turnedSize();
        outline(buffers, cam, origin, origin.offset(size), clear);
    }

    private static void outline(MultiBufferSource buffers, Vec3 cam, Vec3i min, Vec3i max, boolean good) {
        double d = 0.01;
        LevelRenderer.renderLineBox(buffers.getBuffer(RenderType.lines()), min.getX() - cam.x - d, min.getY() - cam.y - d, min.getZ() - cam.z - d,
                max.getX() - cam.x + d, max.getY() - cam.y + d, max.getZ() - cam.z + d, good ? 0.3F : 1, good ? 0.7F : 0.25F, good ? 1 : 0.2F, 1);
    }

    /** Makes a block model see-through: bluish where it fits, red where something is in the way. */
    private record Tint(VertexConsumer to, boolean free) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            if (free) to.setColor(r * 7 / 10, g * 85 / 100, b, 150);
            else to.setColor(r, g * 3 / 10, b * 3 / 10, 170);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }
}
