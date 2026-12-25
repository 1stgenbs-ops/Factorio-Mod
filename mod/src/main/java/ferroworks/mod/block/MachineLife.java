package ferroworks.mod.block;

import ferroworks.core.Proto;
import ferroworks.core.Proto.Kind;
import ferroworks.mod.Content;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/**
 * Smoke, dust and quiet sounds of single-block machines while they work. The game asks for them at random blocks
 * near the player, so this costs the same however large a factory is.
 */
final class MachineLife {
    private MachineLife() {}

    /** Ticks between two sounds of the same kind, so that a hall full of machines hums and does not roar. */
    private static final int PAUSE = 7;
    private static final Map<String, Long> LAST = new HashMap<>();

    static void tick(Proto p, BlockState s, Level level, BlockPos pos, RandomSource r) {
        if (p.isControl()) return;
        Direction front = s.getValue(MachineBlock.FACING);
        switch (p.kind()) {
            case FURNACE -> {
                if (p.burner()) smoke(level, pos, front, 12.5, 23, 12.5, r);
                sound(p.burner() ? "furnace" : "electric_furnace", 0.35, level, pos, r);
            }
            case BOILER -> {
                smoke(level, pos, front, 13.5, 24, 13.5, r);
                sound("boiler", 0.35, level, pos, r);
            }
            case DRILL -> {
                if (p.burner()) smoke(level, pos, front, 12.5, 23, 12.5, r);
                BlockState ground = level.getBlockState(pos.below());
                if (!ground.isAir()) {
                    ParticleOptions dust = new BlockParticleOption(ParticleTypes.BLOCK, ground);
                    for (int i = 0; i < 4; i++) {
                        Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(r);
                        double along = r.nextDouble() - 0.5;
                        level.addParticle(dust, pos.getX() + 0.5 + side.getStepX() * 0.55 + side.getStepZ() * along, pos.getY() + 0.1,
                                pos.getZ() + 0.5 + side.getStepZ() * 0.55 + side.getStepX() * along, side.getStepX() * 0.1, 0.1, side.getStepZ() * 0.1);
                    }
                }
                sound("drill", 0.6, level, pos, r);
            }
            case ENGINE -> {
                if (r.nextInt(3) == 0) puff(ParticleTypes.CLOUD, level, pos, front, 8, 17, 8, 0.03, r);
                sound("steam_engine", 0.6, level, pos, r);
            }
            case CRAFTER -> {
                switch (p.category()) {
                    case "alloying" -> {
                        smoke(level, pos, front, 12.5, 23, 12.5, r);
                        sound("furnace", 0.35, level, pos, r);
                    }
                    case "oil_processing" -> {
                        puff(ParticleTypes.FLAME, level, pos, front, 12.5, 25, 12.5, 0.01, r);
                        if (r.nextInt(3) == 0) puff(ParticleTypes.LARGE_SMOKE, level, pos, front, 12.5, 27, 12.5, 0.02, r);
                        sound("oil_refinery", 0.3, level, pos, r);
                    }
                    case "chemistry" -> sound("chemical_plant", 0.4, level, pos, r);
                    case "centrifuging" -> sound("centrifuge", 0.5, level, pos, r);
                    default -> {
                        if (r.nextInt(4) == 0) puff(ParticleTypes.ELECTRIC_SPARK, level, pos, front, 8, 8, -0.5, 0, r);
                        sound("assembler", 0.6, level, pos, r);
                    }
                }
            }
            case LAB -> sound("lab", 0.35, level, pos, r);
            case PUMPJACK -> sound("pumpjack", 0.6, level, pos, r);
            case MOVER -> sound("fluid_pump", 0.4, level, pos, r);
            case ROBOPORT -> {
                if (r.nextInt(3) == 0) puff(ParticleTypes.ELECTRIC_SPARK, level, pos, front, r.nextBoolean() ? 3 : 13, 17, r.nextBoolean() ? 3 : 13, 0.02, r);
                sound("roboport", 0.4, level, pos, r);
            }
            default -> {}
        }
    }

    /** What rises from a chimney. The place is in the coordinates of a model that faces north. */
    private static void smoke(Level level, BlockPos pos, Direction front, double x, double y, double z, RandomSource r) {
        puff(ParticleTypes.SMOKE, level, pos, front, x, y, z, 0.02, r);
        if (r.nextBoolean()) puff(ParticleTypes.CAMPFIRE_COSY_SMOKE, level, pos, front, x, y, z, 0.035, r);
    }

    private static void puff(ParticleOptions what, Level level, BlockPos pos, Direction front, double x, double y, double z, double up, RandomSource r) {
        double a = x / 16 - 0.5 + (r.nextDouble() - 0.5) * 0.08, b = z / 16 - 0.5 + (r.nextDouble() - 0.5) * 0.08;
        double dx = switch (front) {
            case EAST -> -b;
            case SOUTH -> -a;
            case WEST -> b;
            default -> a;
        };
        double dz = switch (front) {
            case EAST -> a;
            case SOUTH -> -b;
            case WEST -> -a;
            default -> b;
        };
        level.addParticle(what, pos.getX() + 0.5 + dx, pos.getY() + y / 16, pos.getZ() + 0.5 + dz, 0, up, 0);
    }

    private static void sound(String name, double chance, Level level, BlockPos pos, RandomSource r) {
        if (r.nextDouble() > chance) return;
        long now = level.getGameTime();
        Long last = LAST.get(name);
        if (last != null && now >= last && now - last < PAUSE) return;
        LAST.put(name, now);
        SoundEvent s = Content.MACHINE_SOUNDS.get(name).get();
        level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, s, SoundSource.BLOCKS, 1, 0.95F + r.nextFloat() * 0.1F, false);
    }
}
