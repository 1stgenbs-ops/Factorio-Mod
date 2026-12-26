package ferroworks.mod.armor;

import ferroworks.core.swarm.Species;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.net.Packets;
import ferroworks.mod.robot.Crew;
import ferroworks.mod.swarm.SwarmLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** What armour and its equipment do for the players who wear them. */
public final class Suits {
    private Suits() {}

    /** Ticks between two looks at the energy, and what part of a second that is. */
    private static final int STEP = 10;
    private static final double SECOND = STEP / 20.0;
    /** Tenths of a health that a shield wins back in a step, and what each of them costs in kilojoules. */
    private static final int REFILL = 6, COST = 20, COST_MK2 = 30;
    private static final int DISCHARGE_PAUSE = 50;
    /** The effect of the game flickers when it is about to end, so it never gets that far. */
    private static final int SIGHT = 320, SIGHT_AGAIN = 240;

    public static final ResourceLocation SPEED = Ferroworks.id("exoskeleton");
    public static final ResourceKey<DamageType> LASER = ResourceKey.create(Registries.DAMAGE_TYPE, Ferroworks.id("laser")),
            DISCHARGE = ResourceKey.create(Registries.DAMAGE_TYPE, Ferroworks.id("discharge"));
    /** Damage by acid, and what no energy shield keeps off. */
    private static final TagKey<DamageType> ACID = TagKey.create(Registries.DAMAGE_TYPE, Ferroworks.id("acid")),
            THROUGH_SHIELDS = TagKey.create(Registries.DAMAGE_TYPE, Ferroworks.id("bypasses_energy_shield"));

    /** What only matters while a player is there. */
    private static final class Worn {
        int makes, uses;
        double x, z;
        /** Shots that the lasers have ready. */
        double shots;
        LivingEntity target;
        BlockPos nest;
        long discharged = Long.MIN_VALUE / 2;
        boolean sees, equipped;
    }

    private static final Map<ServerPlayer, Worn> WORN = new WeakHashMap<>();

    static void register(IEventBus game) {
        game.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p) tick(p);
        });
        game.addListener(Suits::resist);
        game.addListener(Suits::shield);
        // Before the inventory falls to the ground, and before it is saved.
        game.addListener(EventPriority.LOWEST, (LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) Crew.of(p).home(p);
        });
        game.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) Crew.of(p).home(p);
        });
        game.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) Crew.of(p).home(p);
        });
    }

    /** The armour that somebody wears, or nothing. */
    public static ItemStack worn(LivingEntity e) {
        ItemStack s = e.getItemBySlot(EquipmentSlot.CHEST);
        return s.getItem() instanceof SuitItem ? s : ItemStack.EMPTY;
    }

    /** True for whoever belts do not carry away. Both sides know it. */
    public static boolean standsFirm(Entity e) {
        return e instanceof net.minecraft.world.entity.player.Player p && !worn(p).isEmpty() && SuitItem.charge(worn(p)).firm();
    }

    /** Kilowatts that the armour of a player makes or uses at the moment. */
    static int power(ServerPlayer p, boolean makes) {
        Worn w = WORN.get(p);
        return w == null ? 0 : makes ? w.makes : w.uses;
    }

    // ---- Every tick ----

    private static void tick(ServerPlayer p) {
        Worn w = WORN.computeIfAbsent(p, k -> new Worn());
        ItemStack s = p.isAlive() && !p.isSpectator() ? worn(p) : ItemStack.EMPTY;
        Grid g = SuitItem.grid(s);
        if (g.pieces().isEmpty()) {
            if (w.equipped) undress(p, w);
        } else {
            w.equipped = true;
            if (p.tickCount % STEP == 0) supply(p, s, g, w);
            shoot(p, s, g, w);
        }
        Crew.of(p).tick(p, s, g);
    }

    private static void undress(ServerPlayer p, Worn w) {
        faster(p, 0);
        see(p, w, false);
        w.equipped = false;
        w.makes = w.uses = 0;
        w.shots = 0;
        w.target = null;
        w.nest = null;
    }

    /** Makes energy and hands it out: first to the shields, then to what helps to get around. */
    private static void supply(ServerPlayer p, ItemStack s, Grid g, Worn w) {
        Charge c = SuitItem.charge(s);
        int panels = g.count(Gear.PORTABLE_SOLAR_PANEL);
        ServerLevel level = p.serverLevel();
        int sun = panels > 0 && level.canSeeSky(BlockPos.containing(p.getEyePosition())) ? FactoryLevel.get(level).sun() : 0;
        w.makes = panels * Gear.PORTABLE_SOLAR_PANEL.makes * sun / 1000 + g.count(Gear.PORTABLE_FISSION_REACTOR) * Gear.PORTABLE_FISSION_REACTOR.makes;
        double have = c.energy() + w.makes * SECOND, used = 0;

        int small = g.count(Gear.ENERGY_SHIELD), large = g.count(Gear.ENERGY_SHIELD_MK2), shield = Math.min(c.shield(), g.shield());
        if (shield < g.shield()) {
            double each = (double) (small * COST + large * COST_MK2) / (small + large);
            int more = (int) Math.min(Math.min(REFILL * (small + large), g.shield() - shield), have / each);
            shield += more;
            used += more * each;
        }
        double firm = g.count(Gear.BELT_IMMUNITY) * Gear.BELT_IMMUNITY.uses * SECOND;
        boolean stands = firm > 0 && have - used >= firm;
        if (stands) used += firm;
        double sight = g.count(Gear.NIGHT_VISION) * Gear.NIGHT_VISION.uses * SECOND;
        boolean sees = sight > 0 && have - used >= sight;
        if (sees) used += sight;
        see(p, w, sees);

        int legs = g.count(Gear.EXOSKELETON);
        double walk = legs * Gear.EXOSKELETON.uses * SECOND, part = legs == 0 ? 0 : Math.min(1, (have - used) / walk);
        // They only need energy while the player walks.
        if (Math.abs(p.getX() - w.x) + Math.abs(p.getZ() - w.z) > 0.1 && !p.isPassenger()) used += walk * part;
        w.x = p.getX();
        w.z = p.getZ();
        faster(p, Math.round(legs * Gear.SPEED * part) / 100.0);

        w.uses = (int) (used / SECOND);
        Charge next = new Charge((int) Mth.clamp(have - used, 0, g.capacity()), shield, stands);
        if (!next.equals(c)) s.set(Armory.CHARGE.get(), next);
    }

    private static void faster(ServerPlayer p, double by) {
        modify(p, Attributes.MOVEMENT_SPEED, by, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // Nobody wants to jump at that speed all the time.
        modify(p, Attributes.STEP_HEIGHT, by > 0 ? 0.45 : 0, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void modify(ServerPlayer p, Holder<Attribute> what, double by, AttributeModifier.Operation how) {
        AttributeInstance a = p.getAttribute(what);
        if (a == null) return;
        AttributeModifier is = a.getModifier(SPEED);
        if (by <= 0) {
            if (is != null) a.removeModifier(SPEED);
        } else if (is == null || is.amount() != by) {
            a.addOrUpdateTransientModifier(new AttributeModifier(SPEED, by, how));
        }
    }

    private static void see(ServerPlayer p, Worn w, boolean on) {
        MobEffectInstance is = p.getEffect(MobEffects.NIGHT_VISION);
        // Whoever drank a potion keeps it.
        boolean ours = is != null && is.isAmbient() && !is.isVisible() && !is.showIcon();
        if (on && (is == null || ours && is.getDuration() < SIGHT_AGAIN)) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, SIGHT, 0, true, false, false));
        if (!on && w.sees && ours) p.removeEffect(MobEffects.NIGHT_VISION);
        w.sees = on;
    }

    // ---- Damage ----

    private static void resist(LivingIncomingDamageEvent e) {
        ItemStack s = worn(e.getEntity());
        if (s.isEmpty() || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        Suit suit = ((SuitItem) s.getItem()).suit;
        int percent = e.getSource().is(DamageTypeTags.IS_FIRE) ? suit.fire : e.getSource().is(DamageTypeTags.IS_EXPLOSION) ? suit.blast : e.getSource().is(ACID) ? suit.acid : 0;
        if (percent > 0) e.setAmount(e.getAmount() * (100 - percent) / 100);
    }

    /** Shields take what the armour lets through. */
    private static void shield(LivingDamageEvent.Pre e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getNewDamage() <= 0 || e.getSource().is(THROUGH_SHIELDS)) return;
        ItemStack s = worn(p);
        Charge c = SuitItem.charge(s);
        int shield = s.isEmpty() ? 0 : Math.min(c.shield(), SuitItem.grid(s).shield());
        if (shield <= 0) return;
        float kept = Math.min(e.getNewDamage(), shield / 10F);
        int left = Math.max(0, shield - Mth.ceil(kept * 10));
        s.set(Armory.CHARGE.get(), new Charge(c.energy(), left, c.firm()));
        e.setNewDamage(e.getNewDamage() - kept);
        p.serverLevel().playSound(null, p.blockPosition(), left > 0 ? SoundEvents.AMETHYST_BLOCK_HIT : SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 1, left > 0 ? 0.6F : 1.4F);
        show(p, Packets.Beams.SHIELD, List.of());
    }

    private static void show(ServerPlayer p, int kind, List<Vec3> to) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Packets.Beams(kind, p.getId(), to));
    }

    private static DamageSource source(ServerLevel level, ResourceKey<DamageType> type, ServerPlayer by) {
        return new DamageSource(level.registryAccess().holderOrThrow(type), by, by);
    }

    /** What turrets have learned helps the weapons in the armour, too. */
    private static double strength(ServerLevel level) {
        return (100 + FactoryLevel.get(level).factory.research.damageBonus()) / 100.0;
    }

    private static boolean sees(ServerPlayer p, Vec3 from, Vec3 to) {
        return p.serverLevel().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    /** Enemies in reach that can be seen, the nearest first. */
    private static List<LivingEntity> enemies(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), e -> aim(p, e, eye, range))
                .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(p))).toList();
    }

    private static boolean aim(ServerPlayer p, LivingEntity e, Vec3 eye, double range) {
        return e.isAlive() && SwarmLevel.hostile(e) && e.distanceToSqr(p) <= range * range && sees(p, eye, e.getBoundingBox().getCenter());
    }

    private static void shoot(ServerPlayer p, ItemStack s, Grid g, Worn w) {
        int lasers = g.count(Gear.PERSONAL_LASER_DEFENSE);
        if (lasers == 0) {
            w.shots = 0;
            return;
        }
        w.shots = Math.min(lasers, w.shots + lasers * Gear.SHOTS / 20);
        if (w.shots < 1) return;
        Charge c = SuitItem.charge(s);
        Vec3 eye = p.getEyePosition();
        ServerLevel level = p.serverLevel();
        if (c.energy() < Gear.SHOT) return;
        if (w.target != null && (w.target.level() != level || !aim(p, w.target, eye, Gear.LASER_RANGE))) w.target = null;
        // Looking around costs time, so nobody does it on every tick.
        if (w.target == null && (p.tickCount + p.getId()) % 5 == 0) {
            List<LivingEntity> near = enemies(p, Gear.LASER_RANGE);
            w.target = near.isEmpty() ? null : near.get(0);
            w.nest = w.target != null ? null : FactoryLevel.get(level).swarm.nestNear(eye, Gear.LASER_RANGE);
        }
        if (w.target == null && w.nest == null) return;
        int n = (int) Math.min(w.shots, c.energy() / Gear.SHOT);
        w.shots -= n;
        s.set(Armory.CHARGE.get(), c.energy(c.energy() - n * Gear.SHOT));
        double damage = n * Gear.SHOT_DAMAGE * strength(level);
        Vec3 to = w.target != null ? w.target.getBoundingBox().getCenter() : Vec3.atCenterOf(w.nest);
        if (w.target != null) {
            Vec3 speed = w.target.getDeltaMovement();
            w.target.invulnerableTime = 0;
            w.target.hurt(source(level, LASER, p), (float) damage / Species.POINTS);
            w.target.setDeltaMovement(speed);
        } else {
            FactoryLevel.get(level).swarm.shootNest(w.nest, (int) damage, p);
            w.nest = null;
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 3, 0.12, 0.12, 0.12, 0.05);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.25F, 1.9F);
        show(p, Packets.Beams.LASER, List.of(to));
    }

    /** A blow of electricity that hits everything near the player. */
    public static void discharge(ServerPlayer p) {
        ItemStack s = p.isAlive() && !p.isSpectator() ? worn(p) : ItemStack.EMPTY;
        int devices = SuitItem.grid(s).count(Gear.DISCHARGE_DEFENSE);
        Worn w = WORN.computeIfAbsent(p, k -> new Worn());
        ServerLevel level = p.serverLevel();
        if (devices == 0) {
            say(p, "discharge.none");
            return;
        }
        if (level.getGameTime() - w.discharged < DISCHARGE_PAUSE) return;
        Charge c = SuitItem.charge(s);
        int n = Math.min(devices, c.energy() / Gear.DISCHARGE);
        if (n == 0) {
            say(p, "discharge.empty", GearItem.amount(c.energy(), "J"), GearItem.amount(Gear.DISCHARGE, "J"));
            return;
        }
        List<LivingEntity> near = enemies(p, Gear.DISCHARGE_RANGE);
        if (near.isEmpty()) {
            say(p, "discharge.nobody", Gear.DISCHARGE_RANGE);
            return;
        }
        w.discharged = level.getGameTime();
        s.set(Armory.CHARGE.get(), c.energy(c.energy() - n * Gear.DISCHARGE));
        List<Vec3> to = near.stream().map(e -> e.getBoundingBox().getCenter()).toList();
        for (LivingEntity e : near) {
            e.invulnerableTime = 0;
            e.hurt(source(level, DISCHARGE, p), (float) (n * Gear.DISCHARGE_DAMAGE * strength(level)) / Species.POINTS);
            e.knockback(1.6, p.getX() - e.getX(), p.getZ() - e.getZ());
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 6), p);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.8F, 1.6F);
        show(p, Packets.Beams.ARC, to.size() > 24 ? to.subList(0, 24) : to);
    }

    private static void say(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable("message.ferroworks.armor." + key, args), true);
    }

    /** The key for the window: the armour that is worn comes first, then what is in the hands. */
    public static void open(ServerPlayer p) {
        if (p.isSpectator()) return;
        for (int slot : new int[]{SuitMenu.CHEST, p.getInventory().selected, net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND}) {
            if (!(p.getInventory().getItem(slot).getItem() instanceof SuitItem item) || !item.suit.hasGrid()) continue;
            SuitMenu.open(p, slot);
            return;
        }
        say(p, "no_grid");
    }
}
