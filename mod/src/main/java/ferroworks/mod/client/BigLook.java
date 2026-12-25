package ferroworks.mod.client;

import ferroworks.core.Shape;
import ferroworks.core.node.Body;
import ferroworks.mod.Bodies;
import ferroworks.mod.Content;
import ferroworks.mod.net.Packets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/** What moves in one big machine on this client. Heat, speed and level follow the server slowly. */
final class BigLook {
    /** Ticks that the light takes to run over a machine that has just become complete. */
    static final int SWEEP = 30;
    private static final float ROUNDS = 0.07F, FAR = 48, PLUME = 160;

    /** The colours in which the edges of cubes are painted, so that one can tell them apart from afar. Small machines have the same. */
    static final Map<Shape, Integer> PAINT = Map.of(Shape.CENTRIFUGE, 0x8CCB3C, Shape.OVEN, 0xE4DCCB, Shape.MIXER, 0x4DAF94, Shape.STUDY, 0x6FB9EE, Shape.MINE, 0xF2B91F,
            Shape.WELL, 0xBE4030, Shape.BOILER, 0xDE952C, Shape.EXCHANGER, 0xCF6D3C, Shape.ENGINE, 0xB98D45);
    /** How high the chimney of a large boiler is. */
    static final float CHIMNEY = 1.55F;

    /** Tells where things are. It never changes. */
    final Body body;
    Packets.Big.Info info;
    /** The tick in which it became complete. */
    long since = -SWEEP;
    /** How hot it is or how fast it turns, from 0 to 1, how full it is, and how far it has turned in rounds. */
    private float power, lastPower, level, lastLevel, angle, lastAngle;

    BigLook(Body body, Packets.Big.Info info) {
        this.body = body;
        this.info = info;
        level = lastLevel = goal(info.level());
        power = lastPower = goal(info.load());
    }

    private static float goal(int steps) {
        return (float) steps / Packets.Big.STEPS;
    }

    private static float between(float from, float to, float rest) {
        return to - (to - from) * rest;
    }

    float power(float rest) {
        return between(lastPower, power, rest);
    }

    float level(float rest) {
        return between(lastLevel, level, rest);
    }

    float angle(float rest) {
        return between(lastAngle, angle, rest);
    }

    void tick(long now) {
        lastPower = power;
        lastLevel = level;
        lastAngle = angle;
        float wanted = info.complete() ? goal(info.load()) : 0;
        power += (wanted - power) * (wanted > power ? 0.04F : 0.02F);
        if (power < 0.002F && wanted == 0) power = 0;
        level += (goal(info.level()) - level) * 0.15F;
        angle += power * switch (body.shape) {
            case LINE, STUDY, WELL -> ROUNDS / 3;
            // Heavy things move slowly.
            case GIANT -> ROUNDS / 5;
            case CENTRIFUGE -> ROUNDS * 2;
            default -> ROUNDS;
        };
        if (angle > 1) {
            angle--;
            lastAngle--;
        }
        if (alarm() && now % 24 == 0) sound(SoundEvents.NOTE_BLOCK_BIT.value(), 3, 0.7F);
        if (power > 0.05F) surroundings(now);
    }

    /** True when nothing stands in this place, so that parts of the machine may stick out there. */
    boolean free(int x, int y, int z) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.getBlockState(BlockPos.of(body.at(x, y, z))).isAir();
    }

    /** A reactor that is too hot. */
    private boolean alarm() {
        return body.shape == Shape.REACTOR && info.complete() && info.fluid() == 1;
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) play(level, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), Bodies.box(body), sound, volume, pitch);
    }

    /** Smoke, steam and sounds. */
    private void surroundings(long now) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        AABB box = Bodies.box(body);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        // The cloud over a cooling tower is seen from far away.
        double far = body.shape == Shape.COOLER ? PLUME : FAR;
        if (level == null || box.distanceToSqr(eye) > far * far) return;
        RandomSource r = level.random;
        double x = box.getCenter().x, z = box.getCenter().z;
        switch (body.shape) {
            case FURNACE -> {
                if (r.nextFloat() < power * 0.35F) puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, x, box.maxY, z, 0.8, 0.07);
                if (r.nextInt(12) == 0) puff(level, ParticleTypes.LAVA, x, box.maxY, z, 0.6, 0);
                if (now % 50 == 0) play(level, eye, box, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, power * 2, 0.6F);
            }
            case TOWER -> {
                if (r.nextFloat() < power * 0.3F) puff(level, ParticleTypes.CLOUD, x, box.maxY, z, 0.8, 0.12);
                if (r.nextFloat() < power * 0.5F) puff(level, ParticleTypes.FLAME, x, box.maxY + 0.1, z, 0.15, 0.05);
                if (now % 70 == 0) play(level, eye, box, SoundEvents.BREWING_STAND_BREW, power, 0.5F);
            }
            case TURBINE -> {
                // Steam leaves along the whole roof.
                if (r.nextFloat() < power * 0.6F) {
                    puff(level, ParticleTypes.CLOUD, box.minX + r.nextDouble() * box.getXsize(), box.maxY, box.minZ + r.nextDouble() * box.getZsize(), 0, 0.15);
                }
                if (now % 40 == 0) play(level, eye, box, SoundEvents.BEACON_AMBIENT, power * 1.5F, 0.5F + power * 0.9F);
            }
            case REACTOR -> {
                if (now % 40 == 0) play(level, eye, box, SoundEvents.BEACON_AMBIENT, 0.5F + power, 0.5F);
            }
            case COOLER -> {
                float wide = body.size().width() * 0.55F;
                if (r.nextFloat() < power * (0.35F + wide * 0.09F)) {
                    double spread = wide * 0.7;
                    level.addAlwaysVisibleParticle(Content.PLUME.get(), true, x + (r.nextDouble() - 0.5) * spread, box.maxY - 1, z + (r.nextDouble() - 0.5) * spread,
                            0, 0.10 + 0.05 * power, 0);
                }
                if (now % 60 == 0) play(level, eye, box, SoundEvents.WEATHER_RAIN_ABOVE, power * 0.6F, 0.7F);
            }
            case VESSEL -> {
                if (r.nextFloat() < power * 0.15F) puff(level, ParticleTypes.CLOUD, x, box.maxY, z, 0.8, 0.08);
                if (now % 30 == 0) play(level, eye, box, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, power * 1.5F, 0.6F);
            }
            case LINE -> {
                // Sparks fly at one of the arms.
                if (r.nextFloat() < power * 0.5F) {
                    BlockPos arm = BlockPos.of(body.at(r.nextBoolean() ? 1 : 3, 1, 2 + 2 * r.nextInt((body.size().depth() - 3) / 2)));
                    double toBelt = 0.62, ax = x - arm.getX() - 0.5, az = z - arm.getZ() - 0.5;
                    boolean along = body.control.dir.dx != 0;
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK, arm.getX() + 0.5 + (along ? 0 : Math.signum(ax) * toBelt), arm.getY() + 0.65,
                            arm.getZ() + 0.5 + (along ? Math.signum(az) * toBelt : 0), (r.nextDouble() - 0.5) * 0.6, 0.3, (r.nextDouble() - 0.5) * 0.6);
                }
                if (now % 16 == 0) play(level, eye, box, now % 32 == 0 ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT, power * 0.35F, 1.3F);
            }
            case CENTRIFUGE -> hum(now, level, eye, box, "centrifuge", 30, 0.7F);
            case OVEN -> {
                if (r.nextFloat() < power * 0.15F) puff(level, ParticleTypes.SMOKE, x, box.maxY, z, 0.8, 0.05);
                hum(now, level, eye, box, "electric_furnace", 40, 0.7F);
            }
            case MIXER -> {
                if (r.nextFloat() < power * 0.1F) puff(level, ParticleTypes.CLOUD, x, box.maxY, z, 0.6, 0.06);
                // Its bubbles are by far the loudest of these sounds, so they get half the volume.
                hum(now, level, eye, box, "chemical_plant", 30, 0.7F, 0.5F);
            }
            case STUDY -> {
                if (r.nextFloat() < power * 0.12F) puff(level, ParticleTypes.END_ROD, x, box.maxY, z, 0.8, 0.03);
                hum(now, level, eye, box, "lab", 50, 0.8F);
            }
            case MINE -> {
                dust(level, box);
                hum(now, level, eye, box, "drill", 20, 0.7F);
            }
            case WELL -> hum(now, level, eye, box, "pumpjack", 43, 0.75F);
            // Once for every stroke at full speed.
            case GIANT -> hum(now, level, eye, box, "pumpjack", 71, 0.5F, 1.3F);
            case BOILER -> {
                if (r.nextFloat() < power * 0.4F) {
                    BlockPos stack = BlockPos.of(body.at(0, 3, 2));
                    if (free(0, 3, 2) && free(0, 4, 2)) puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, stack.getX() + 0.5, stack.getY() + CHIMNEY, stack.getZ() + 0.5, 0.1, 0.06);
                    else puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, x, box.maxY, z, 0.6, 0.06);
                }
                hum(now, level, eye, box, "boiler", 40, 0.7F);
            }
            case EXCHANGER -> {
                if (r.nextFloat() < power * 0.25F) puff(level, ParticleTypes.CLOUD, x, box.maxY, z, 0.8, 0.08);
                hum(now, level, eye, box, "boiler", 50, 0.9F);
            }
            case ENGINE -> {
                // One puff for each stroke, and it moves along the roof.
                if (now % 8 == 0) {
                    BlockPos roof = BlockPos.of(body.at(1, 2, 1 + (int) (now / 8 % 3)));
                    puff(level, ParticleTypes.CLOUD, roof.getX() + 0.5, box.maxY, roof.getZ() + 0.5, 0.2, 0.05 + 0.08 * power);
                }
                hum(now, level, eye, box, "steam_engine", 22, 0.65F);
            }
            // Joined machines smoke and crackle on their own.
            case TANK, BANK, JOINED -> {}
        }
    }

    /** The sound of the small machine, deeper and louder. */
    private void hum(long now, ClientLevel level, Vec3 eye, AABB box, String machine, int every, float pitch) {
        hum(now, level, eye, box, machine, every, pitch, 1);
    }

    private void hum(long now, ClientLevel level, Vec3 eye, AABB box, String machine, int every, float pitch, float volume) {
        if ((now + body.control.id) % every == 0) play(level, eye, box, Content.MACHINE_SOUNDS.get(machine).get(), volume * (0.5F + power * 1.5F), pitch * (0.9F + 0.1F * power));
    }

    /** What a large drill throws out at its foot. */
    private void dust(ClientLevel level, AABB box) {
        RandomSource r = level.random;
        if (r.nextFloat() > power * 0.7F) return;
        BlockState ground = level.getBlockState(BlockPos.of(body.at(1, 0, 1)).below());
        if (ground.isAir()) return;
        ParticleOptions what = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < 4; i++) {
            Direction side = Direction.Plane.HORIZONTAL.getRandomDirection(r);
            double along = (r.nextDouble() - 0.5) * 3, dx = side.getStepX(), dz = side.getStepZ();
            level.addParticle(what, box.getCenter().x + dx * 1.55 + dz * along, box.minY + 0.1, box.getCenter().z + dz * 1.55 + dx * along, dx * 0.12, 0.12, dz * 0.12);
        }
    }

    private static void puff(ClientLevel level, ParticleOptions kind, double x, double y, double z, double spread, double up) {
        RandomSource r = level.random;
        level.addParticle(kind, x + (r.nextDouble() - 0.5) * spread, y + 0.1, z + (r.nextDouble() - 0.5) * spread, (r.nextDouble() - 0.5) * 0.02, up, (r.nextDouble() - 0.5) * 0.02);
    }

    /** Sounds come from the part of the machine that is nearest to the player. */
    private static void play(ClientLevel level, Vec3 eye, AABB box, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(Math.clamp(eye.x, box.minX, box.maxX), Math.clamp(eye.y, box.minY, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ),
                sound, SoundSource.BLOCKS, volume, pitch, false);
    }
}
