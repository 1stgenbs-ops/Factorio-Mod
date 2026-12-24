package ferroworks.mod.link;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidType;

import java.util.function.Supplier;

/** A fluid that only exists inside pipes and tanks, never as a block. It is how other mods know our oil and steam. */
public final class PipeFluid extends Fluid {
    private final Supplier<FluidType> type;

    public PipeFluid(Supplier<FluidType> type) {
        this.type = type;
    }

    @Override
    public FluidType getFluidType() {
        return type.get();
    }

    @Override
    public Item getBucket() {
        return Items.AIR;
    }

    @Override
    protected boolean canBeReplacedWith(FluidState s, BlockGetter level, BlockPos pos, Fluid fluid, Direction direction) {
        return true;
    }

    @Override
    protected Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState s) {
        return Vec3.ZERO;
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return 0;
    }

    @Override
    protected float getExplosionResistance() {
        return 0;
    }

    @Override
    public float getHeight(FluidState s, BlockGetter level, BlockPos pos) {
        return 0;
    }

    @Override
    public float getOwnHeight(FluidState s) {
        return 0;
    }

    @Override
    protected BlockState createLegacyBlock(FluidState s) {
        return Blocks.AIR.defaultBlockState();
    }

    @Override
    public boolean isSource(FluidState s) {
        return true;
    }

    @Override
    public int getAmount(FluidState s) {
        return 8;
    }

    @Override
    public VoxelShape getShape(FluidState s, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }
}
