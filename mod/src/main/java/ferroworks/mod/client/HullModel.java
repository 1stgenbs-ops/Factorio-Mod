package ferroworks.mod.client;

import ferroworks.core.Proto.Kind;
import ferroworks.core.Shape;
import ferroworks.core.node.Body;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.block.MachineBlock;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Casing and glass of a complete machine flow together into one hull. Each side of a block is drawn in quarters, and
 * each quarter shows an edge only where the hull or its material ends. Cubes have edges in a colour of their own. Rotors, stirrers and other parts that move are not drawn here.
 */
final class HullModel extends BakedModelWrapper<BakedModel> {
    /** For each side and quarter one of the pictures: 0 with both edges, 1 and 2 with one, 3 with a corner only, 4 with none. */
    private static final ModelProperty<byte[]> LOOK = new ModelProperty<>();
    private static final int PICTURES = 5, PLAIN = 4;
    private static final Set<String> TURNS = Set.of("turbine_shaft", "turbine_blade", "stirrer", "centrifuge_rotor", "drill_head", "research_lens", "pump_plunger",
            "crankshaft");

    /** The shape of the machine when it has a colour of its own. */
    private static final ModelProperty<Shape> PAINT = new ModelProperty<>();

    /** By side, picture and quarter. The last quarter is the whole side. Null for parts of a rotor. */
    private final BakedQuad[][][] quads;
    /** The frame once more, in the colour of the machine. Empty for glass. */
    private final Map<Shape, BakedQuad[][][]> trims;

    private HullModel(BakedModel plain, BakedQuad[][][] quads, Map<Shape, BakedQuad[][][]> trims) {
        super(plain);
        this.quads = quads;
        this.trims = trims;
    }

    static void wrap(ModelEvent.ModifyBakingResult e) {
        Map<Shape, BakedQuad[][][]> painted = new EnumMap<>(Shape.class);
        BakedQuad[][][] trim = bake("hull_trim", PLAIN, e.getTextureGetter());
        BigLook.PAINT.forEach((shape, color) -> painted.put(shape, paint(trim, color)));
        Content.MACHINES.forEach((name, block) -> {
            Kind kind = ((MachineBlock) block.get()).proto.kind();
            boolean hull = kind == Kind.CASING || kind == Kind.GLASS;
            if (!hull && !TURNS.contains(name)) return;
            BakedQuad[][][] quads = hull ? bake(name, PICTURES, e.getTextureGetter()) : null;
            for (BlockState s : block.get().getStateDefinition().getPossibleStates()) {
                ModelResourceLocation at = BlockModelShaper.stateToModelLocation(s);
                e.getModels().computeIfPresent(at, (k, plain) -> new HullModel(plain, quads, kind == Kind.CASING ? painted : Map.of()));
            }
        });
    }

    /** The same surfaces in another colour. */
    private static BakedQuad[][][] paint(BakedQuad[][][] plain, int color) {
        // Each corner of a surface is eight numbers long, and the fourth one is its colour with red and blue swapped.
        int swapped = 0xFF000000 | (color & 0xFF) << 16 | color & 0xFF00 | color >> 16 & 0xFF;
        BakedQuad[][][] quads = new BakedQuad[6][plain[0].length][5];
        for (int side = 0; side < 6; side++) {
            for (int picture = 0; picture < quads[side].length; picture++) {
                for (int quarter = 0; quarter < 5; quarter++) {
                    BakedQuad q = plain[side][picture][quarter];
                    int[] data = q.getVertices().clone();
                    for (int i = 3; i < data.length; i += data.length / 4) data[i] = swapped;
                    quads[side][picture][quarter] = new BakedQuad(data, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion());
                }
            }
        }
        return quads;
    }

    private static BakedQuad[][][] bake(String name, int pictures, Function<Material, TextureAtlasSprite> textures) {
        FaceBakery bakery = new FaceBakery();
        BakedQuad[][][] quads = new BakedQuad[6][pictures][5];
        for (int picture = 0; picture < pictures; picture++) {
            TextureAtlasSprite s = textures.apply(new Material(InventoryMenu.BLOCK_ATLAS, Ferroworks.id("block/" + name + (picture == 0 ? "" : "_" + picture))));
            for (Direction side : Direction.values()) {
                for (int quarter = 0; quarter < 5; quarter++) {
                    float u0 = quarter % 2 * 8, v0 = quarter / 2 * 8, u1 = u0 + 8, v1 = v0 + 8;
                    if (quarter == 4) {
                        u0 = v0 = 0;
                        u1 = v1 = 16;
                    }
                    Vector3f a = corner(side, u0, v0), b = corner(side, u1, v1);
                    BlockElementFace face = new BlockElementFace(side, BlockElementFace.NO_TINT, "", new BlockFaceUV(new float[] {u0, v0, u1, v1}, 0));
                    quads[side.ordinal()][picture][quarter] = bakery.bakeQuad(new Vector3f(a).min(b), new Vector3f(a).max(b), face, s, side,
                            BlockModelRotation.X0_Y0, null, true);
                }
            }
        }
        return quads;
    }

    /** A point of a side of the block, by its place in the picture. */
    private static Vector3f corner(Direction side, float u, float v) {
        float w = 16 - u, h = 16 - v;
        return switch (side) {
            case NORTH -> new Vector3f(w, h, 0);
            case SOUTH -> new Vector3f(u, h, 16);
            case WEST -> new Vector3f(0, h, u);
            case EAST -> new Vector3f(16, h, w);
            case UP -> new Vector3f(u, 16, v);
            case DOWN -> new Vector3f(u, 0, h);
        };
    }

    /** Where the right end of the picture is. */
    private static Direction right(Direction side) {
        return switch (side) {
            case NORTH -> Direction.WEST;
            case WEST -> Direction.SOUTH;
            case EAST -> Direction.NORTH;
            default -> Direction.EAST;
        };
    }

    private static Direction bottom(Direction side) {
        return side == Direction.UP ? Direction.SOUTH : side == Direction.DOWN ? Direction.NORTH : Direction.DOWN;
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        Body body = ClientFactory.INSTANCE.formedAt(pos.asLong());
        if (body == null) return data;
        byte[] look = new byte[24];
        if (quads != null) {
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (Direction side : Direction.values()) {
                Direction right = right(side), bottom = bottom(side);
                for (int quarter = 0; quarter < 4; quarter++) {
                    Direction h = quarter % 2 == 0 ? right.getOpposite() : right, v = quarter / 2 == 0 ? bottom.getOpposite() : bottom;
                    boolean beside = same(level, body, state, at.setWithOffset(pos, h)), over = same(level, body, state, at.setWithOffset(pos, v));
                    look[side.ordinal() * 4 + quarter] = (byte) (beside && over ? same(level, body, state, at.move(h)) ? PLAIN : 3 : beside ? 1 : over ? 2 : 0);
                }
            }
        }
        return data.derive().with(LOOK, look).with(PAINT, body.shape).build();
    }

    private static boolean same(BlockAndTintGetter level, Body body, BlockState state, BlockPos at) {
        return body.covers(at.asLong()) && level.getBlockState(at).is(state.getBlock());
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
        byte[] look = data.get(LOOK);
        if (look == null) return super.getQuads(state, side, random, data, type);
        if (quads == null || side == null) return List.of();
        BakedQuad[][] of = quads[side.ordinal()];
        int i = side.ordinal() * 4;
        BakedQuad[][][] painted = trims.get(data.get(PAINT));
        BakedQuad[][] trim = painted == null ? null : painted[side.ordinal()];
        // The colour lies right on the wall, so it has to consist of the same pieces.
        if (look[i] == look[i + 1] && look[i] == look[i + 2] && look[i] == look[i + 3]) {
            return trim == null || look[i] == PLAIN ? List.of(of[look[i]][4]) : List.of(of[look[i]][4], trim[look[i]][4]);
        }
        List<BakedQuad> list = new ArrayList<>(8);
        for (int quarter = 0; quarter < 4; quarter++) list.add(of[look[i + quarter]][quarter]);
        for (int quarter = 0; trim != null && quarter < 4; quarter++) if (look[i + quarter] != PLAIN) list.add(trim[look[i + quarter]][quarter]);
        return list;
    }
}
