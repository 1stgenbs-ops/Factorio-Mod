package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ferroworks.core.Proto;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Shows how far a beacon reaches, and which machines it would help: for the one that is about to be placed, and for the one under the crosshair. */
final class BeaconReach {
    private BeaconReach() {}

    static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) return;
        BlockPos at = hit.getBlockPos();
        Proto beacon = proto(mc, at);
        if (beacon == null || beacon.kind() != Proto.Kind.BEACON) {
            beacon = held(mc.player);
            if (beacon == null) return;
            if (!mc.level.getBlockState(at).canBeReplaced()) at = at.relative(hit.getDirection());
        }
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        PoseStack pose = new PoseStack();
        Vec3 cam = e.getCamera().getPosition();
        pose.translate(-cam.x, -cam.y, -cam.z);
        int r = beacon.reach();
        LevelRenderer.renderLineBox(pose, lines, new AABB(at).inflate(r + 0.01), 0.4F, 0.8F, 1, 0.9F);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            Proto m = proto(mc, p);
            if (m != null && m.slots() > 0 && m.kind() != Proto.Kind.BEACON) LevelRenderer.renderLineBox(pose, lines, new AABB(p).inflate(0.02), 0.4F, 1, 0.55F, 0.9F);
        }
        buffers.endBatch(RenderType.lines());
    }

    private static Proto proto(Minecraft mc, BlockPos at) {
        return mc.level.getBlockState(at).getBlock() instanceof MachineBlock b ? b.proto : null;
    }

    private static Proto held(Player p) {
        for (ItemStack s : new ItemStack[] {p.getMainHandItem(), p.getOffhandItem()}) {
            if (s.getItem() instanceof BlockItem i && i.getBlock() instanceof MachineBlock b && b.proto.kind() == Proto.Kind.BEACON) return b.proto;
        }
        return null;
    }
}
