package ferroworks.mod.client;

import ferroworks.core.Proto;
import ferroworks.core.Shape;
import ferroworks.core.node.Big;
import ferroworks.core.node.Body;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashSet;
import java.util.Set;

/** In-world preview of the blocks a larger machine still needs. */
public final class Hologram {
    private static final Set<Long> SHOWN = new HashSet<>();

    private Hologram() {}

    /** Holograms that the player switched on from a window. They stay until switched off, even once the machine is complete. */
    private static final Set<Long> PINNED = new HashSet<>();

    /** Switches the hologram of this control block on or off, from its window. */
    public static void toggle(long control) {
        if (SHOWN.remove(control)) {
            PINNED.remove(control);
        } else {
            PINNED.add(control);
            SHOWN.add(control);
        }
    }

    public static boolean shown(long control) {
        return SHOWN.contains(control);
    }

    public static void accept(Packets.Preview p) {
        if (p.toggle()) {
            if (!SHOWN.remove(p.control())) SHOWN.add(p.control());
        } else {
            SHOWN.add(p.control());
        }
    }

    static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || SHOWN.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        SHOWN.removeIf(control -> {
            Body body = body(control);
            if (body == null) return true;
            BigLook look = ClientFactory.INSTANCE.big.get(control);
            if (look != null && look.info.complete() && !PINNED.contains(control)) return true;
            if (look != null && look.info.complete() && PINNED.contains(control)) {
                outlineAll(mc, buffers, cam, body);
                return false;
            }
            draw(mc, buffers, cam, body);
            return false;
        });
        buffers.endBatch();
    }

    private static Body body(long control) {
        if (ClientFactory.INSTANCE.factory() == null) return null;
        if (!(ClientFactory.INSTANCE.factory().at(control) instanceof Big b) || b.body() == null) return null;
        BigLook look = ClientFactory.INSTANCE.big.get(control);
        return look != null ? look.body : b.body();
    }

    private static void draw(Minecraft mc, MultiBufferSource buffers, Vec3 cam, Body body) {
        Shape.Size size = body.size();
        for (int y = 0; y < size.height(); y++) {
            for (int z = 0; z < size.depth(); z++) {
                for (int x = 0; x < size.width(); x++) {
                    Shape.Cell cell = body.shape.cell(size, x, y, z);
                    if (cell == Shape.Cell.OUTSIDE || cell == Shape.Cell.CONTROL) continue;
                    BlockPos pos = BlockPos.of(body.at(x, y, z));
                    BlockState state = mc.level.getBlockState(pos);
                    int color = color(body, cell, state);
                    if (color == 0) continue;
                    outline(buffers, cam, pos, color);
                }
            }
        }
    }

    /** The whole shape in cyan, for a machine that is already complete. */
    private static void outlineAll(Minecraft mc, MultiBufferSource buffers, Vec3 cam, Body body) {
        Shape.Size size = body.size();
        for (int y = 0; y < size.height(); y++) for (int z = 0; z < size.depth(); z++) for (int x = 0; x < size.width(); x++) {
            Shape.Cell cell = body.shape.cell(size, x, y, z);
            if (cell == Shape.Cell.OUTSIDE) continue;
            outline(buffers, cam, BlockPos.of(body.at(x, y, z)), cell == Shape.Cell.OPEN ? 0xFFC040 : 0x40C8FF);
        }
    }

    /** 0 when the cell is fine. Cyan casing, amber ports and interior, red wrong blocks. */
    private static int color(Body body, Shape.Cell cell, BlockState state) {
        Proto proto = state.getBlock() instanceof MachineBlock m ? m.proto : null;
        boolean air = state.isAir() || state.canBeReplaced();
        if (cell == Shape.Cell.OPEN || cell.inner() && !body.shape.needs(cell)) {
            if (air) return 0;
            if (proto != null && proto.kind() == Proto.Kind.INNER && proto.category().equals(cell.name())) return 0;
            return 0xFF3030;
        }
        if (proto instanceof Proto p) {
            if (p.kind() == Proto.Kind.PORT && (cell == Shape.Cell.WALL || cell == Shape.Cell.EDGE)) return 0;
            if ((cell == Shape.Cell.EDGE || cell == Shape.Cell.WALL) && body.isWall(p, cell)) return 0;
            if (p.kind() == Proto.Kind.INNER && p.category().equals(cell.name())) return 0;
        }
        if (air) {
            if (cell == Shape.Cell.EDGE || cell == Shape.Cell.WALL) return 0x40C8FF;
            return 0xFFC040;
        }
        return 0xFF3030;
    }

    private static void outline(MultiBufferSource buffers, Vec3 cam, BlockPos pos, int color) {
        double d = 0.02;
        LevelRenderer.renderLineBox(buffers.getBuffer(RenderType.lines()),
                pos.getX() - cam.x + d, pos.getY() - cam.y + d, pos.getZ() - cam.z + d,
                pos.getX() + 1 - cam.x - d, pos.getY() + 1 - cam.y - d, pos.getZ() + 1 - cam.z - d,
                (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 0.9F);
    }
}
