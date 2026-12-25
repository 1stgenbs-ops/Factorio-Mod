package ferroworks.mod.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * An abandoned factory ruin: one {@link RuinPiece} per structure. Overworld ruins stand on the surface of the middle of
 * their chunk and settle onto the ground when they are placed. Nether ruins are put at a fixed height and look for a
 * cavern floor when they are placed, because the Nether surface height map is the top of the bedrock roof.
 */
public class RuinStructure extends Structure {
    public static final MapCodec<RuinStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            settingsCodec(i),
            Codec.STRING.fieldOf("ruin").forGetter(s -> s.kind.id)
    ).apply(i, RuinStructure::new));

    public final RuinKind kind;

    public RuinStructure(StructureSettings settings, String ruin) {
        super(settings);
        RuinKind k = RuinKind.byId(ruin);
        if (k == null) throw new IllegalArgumentException("unknown ruin " + ruin);
        this.kind = k;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(context.random());
        int x = chunk.getMiddleBlockX() - kind.width / 2, z = chunk.getMiddleBlockZ() - kind.depth / 2;
        if (kind.nether) {
            // The floor is found later; start in the middle of the cavern band.
            return Optional.of(new GenerationStub(new BlockPos(chunk.getMiddleBlockX(), 64, chunk.getMiddleBlockZ()),
                    b -> b.addPiece(new RuinPiece(kind, x, 32, z, facing, context.random().nextLong()))));
        }
        return onTopOfChunkCenter(context, Heightmap.Types.WORLD_SURFACE_WG, b -> {
            int y = context.chunkGenerator().getBaseHeight(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(),
                    Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            b.addPiece(new RuinPiece(kind, x, y, z, facing, context.random().nextLong()));
        });
    }

    @Override
    public StructureType<?> type() {
        return Content.RUIN_STRUCTURE.get();
    }
}
