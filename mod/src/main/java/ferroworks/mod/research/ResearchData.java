package ferroworks.mod.research;

import ferroworks.core.Research;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.block.Handling;
import ferroworks.mod.net.Packets;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keeps the research of a world. All players and dimensions share it. */
public final class ResearchData extends SavedData {
    /** Ticks between updates for the players. */
    private static final int SYNC = 10;

    public final Research research = new Research();
    private Packets.ResearchState sent;

    public static ResearchData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(() -> new ResearchData(server, new CompoundTag()),
                (tag, registries) -> load(server, tag)), "ferroworks_research");
    }

    public static ResearchData load(MinecraftServer server, CompoundTag tag) {
        return new ResearchData(server, tag);
    }

    public static void register(IEventBus bus) {
        bus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % SYNC == 0) get(e.getServer()).sync();
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> Handling.forget(e.getEntity()));
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, Packets.ResearchState.of(get(p.server).research));
        });
    }

    private ResearchData(MinecraftServer server, CompoundTag tag) {
        Technology.load(research, server.registryAccess());
        Map<String, Long> progress = new HashMap<>();
        CompoundTag p = tag.getCompound("progress");
        for (String name : p.getAllKeys()) progress.put(name, p.getLong(name));
        research.restore(strings(tag, "done"), progress, strings(tag, "queue"));
        research.finished = t -> {
            FactoryLevel.wakeAll();
            server.getPlayerList().broadcastSystemMessage(Component.translatable("message.ferroworks.research.finished", Technology.title(t.name())), false);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.2F);
            }
        };
    }

    private static List<String> strings(CompoundTag tag, String key) {
        return tag.getList(key, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }

    private static ListTag list(Collection<String> strings) {
        ListTag l = new ListTag();
        for (String s : strings) l.add(StringTag.valueOf(s));
        return l;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("done", list(research.done()));
        tag.put("queue", list(research.queue()));
        CompoundTag p = new CompoundTag();
        research.progress().forEach(p::putLong);
        tag.put("progress", p);
        return tag;
    }

    /** Labs change the research directly, so this compares it with what the players know. */
    private void sync() {
        Packets.ResearchState now = Packets.ResearchState.of(research);
        if (now.equals(sent)) return;
        sent = now;
        setDirty();
        PacketDistributor.sendToAllPlayers(now);
    }

    /** The world may be saved between two updates. */
    @Override
    public boolean isDirty() {
        return super.isDirty() || research.current() != null;
    }
}
