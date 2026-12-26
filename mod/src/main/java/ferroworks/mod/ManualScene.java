package ferroworks.mod;

import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small grid of real blocks that the Field Manual shows in 3D. It keeps the blocks, the size around them and the list
 * of blocks used. Drawing it is done on the client, see ManualSceneRenderer.
 */
public final class ManualScene {
    /** One block in the scene. */
    public record Cell(int x, int y, int z, BlockState state) {}

    /** One kind of block in the scene, with how many there are and the item that stands for it. */
    public record Used(Block block, ItemStack icon, int count) {}

    private final List<Cell> cells;
    private final int minX, minY, minZ, maxX, maxY, maxZ;

    private ManualScene(List<Cell> cells) {
        this.cells = List.copyOf(cells);
        int ax = Integer.MAX_VALUE, ay = Integer.MAX_VALUE, az = Integer.MAX_VALUE;
        int bx = Integer.MIN_VALUE, by = Integer.MIN_VALUE, bz = Integer.MIN_VALUE;
        for (Cell c : cells) {
            ax = Math.min(ax, c.x()); ay = Math.min(ay, c.y()); az = Math.min(az, c.z());
            bx = Math.max(bx, c.x()); by = Math.max(by, c.y()); bz = Math.max(bz, c.z());
        }
        minX = ax; minY = ay; minZ = az; maxX = bx; maxY = by; maxZ = bz;
    }

    public List<Cell> cells() {
        return cells;
    }

    public boolean isEmpty() {
        return cells.isEmpty();
    }

    public int sizeX() { return maxX - minX + 1; }
    public int sizeY() { return maxY - minY + 1; }
    public int sizeZ() { return maxZ - minZ + 1; }

    /** How many layers the scene has, counted from its lowest block. */
    public int layers() {
        return sizeY();
    }

    /** The layer of a cell, 0 for the lowest layer. */
    public int layer(Cell c) {
        return c.y() - minY;
    }

    public double centerX() { return (minX + maxX + 1) / 2.0; }
    public double centerY() { return (minY + maxY + 1) / 2.0; }
    public double centerZ() { return (minZ + maxZ + 1) / 2.0; }

    /** The blocks used, most used first, each with its item icon. */
    public List<Used> used() {
        Map<Block, Integer> counts = new LinkedHashMap<>();
        for (Cell c : cells) counts.merge(c.state().getBlock(), 1, Integer::sum);
        List<Used> out = new ArrayList<>();
        counts.forEach((block, n) -> {
            Item item = block.asItem();
            if (item != net.minecraft.world.item.Items.AIR) out.add(new Used(block, new ItemStack(item), n));
        });
        out.sort((a, b) -> Integer.compare(b.count(), a.count()));
        return out;
    }

    public static final class Builder {
        private final Map<Long, Cell> cells = new LinkedHashMap<>();

        public Builder set(int x, int y, int z, BlockState state) {
            cells.put(net.minecraft.core.BlockPos.asLong(x, y, z), new Cell(x, y, z, state));
            return this;
        }

        public boolean isEmpty(int x, int y, int z) {
            return !cells.containsKey(net.minecraft.core.BlockPos.asLong(x, y, z));
        }

        private boolean has(int x, int y, int z) {
            return cells.containsKey(net.minecraft.core.BlockPos.asLong(x, y, z));
        }

        /** Joins pipes, heat pipes and rails to the neighbours in the scene, so they look connected. */
        public ManualScene build() {
            Map<Long, Cell> joined = new HashMap<>();
            for (Cell c : cells.values()) {
                BlockState s = c.state();
                for (Direction d : Direction.values()) {
                    BooleanProperty side = ferroworks.mod.block.MachineBlock.side(d);
                    if (!s.hasProperty(side)) continue;
                    boolean there = has(c.x() + d.getStepX(), c.y() + d.getStepY(), c.z() + d.getStepZ());
                    // Pipes also join machines next to them; rails only join other rails.
                    if (!there && s.getBlock() instanceof ferroworks.mod.block.MachineBlock m && m.proto.kind() != ferroworks.core.Proto.Kind.RAIL) {
                        Cell n = cells.get(net.minecraft.core.BlockPos.asLong(c.x() + d.getStepX(), c.y() + d.getStepY(), c.z() + d.getStepZ()));
                        there = n != null;
                    }
                    if (s.getBlock() instanceof ferroworks.mod.block.MachineBlock m && m.proto.kind() == ferroworks.core.Proto.Kind.RAIL) {
                        Cell n = cells.get(net.minecraft.core.BlockPos.asLong(c.x() + d.getStepX(), c.y(), c.z() + d.getStepZ()));
                        there = n != null && n.state().getBlock() == s.getBlock();
                    }
                    s = s.setValue(side, there);
                }
                joined.put(net.minecraft.core.BlockPos.asLong(c.x(), c.y(), c.z()), new Cell(c.x(), c.y(), c.z(), s));
            }
            List<Cell> out = new ArrayList<>();
            for (Cell c : cells.values()) out.add(joined.get(net.minecraft.core.BlockPos.asLong(c.x(), c.y(), c.z())));
            return new ManualScene(out);
        }
    }
}
