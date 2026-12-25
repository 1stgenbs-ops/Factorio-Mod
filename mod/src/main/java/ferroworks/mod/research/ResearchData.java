package ferroworks.mod.research;

import ferroworks.core.Research;
import ferroworks.core.node.Lab;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Guide;
import ferroworks.mod.block.Handling;
import ferroworks.mod.net.Packets;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
            if (e.getServer().getTickCount() % SYNC == 0) get(e.getServer()).sync(e.getServer());
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> Handling.forget(e.getEntity()));
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            PacketDistributor.sendToPlayer(p, state(p.server));
            if (!get(p.server).research.done().isEmpty()) Guide.RESEARCH.reach(p);
        });
    }

    private ResearchData(MinecraftServer server, CompoundTag tag) {
        Technology.load(research, server.registryAccess());
        Map<String, Long> progress = new HashMap<>();
        CompoundTag p = tag.getCompound("progress");
        for (String name : p.getAllKeys()) progress.put(name, p.getLong(name));
        Map<String, Integer> levels = new HashMap<>();
        CompoundTag l = tag.getCompound("levels");
        for (String name : l.getAllKeys()) levels.put(name, l.getInt(name));
        research.restore(strings(tag, "done"), progress, strings(tag, "queue"), levels);
        research.finished = t -> {
            FactoryLevel.wakeAll();
            MutableComponent news = Component.translatable("message.ferroworks.research.finished", Technology.title(t, research.level(t.name())));
            if (research.queue().isEmpty()) news.append(Component.translatable("message.ferroworks.research.choose", Component.keybind("key.ferroworks.research")).withStyle(ChatFormatting.GRAY));
            server.getPlayerList().broadcastSystemMessage(news, false);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                Guide.RESEARCH.reach(player);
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
        CompoundTag l = new CompoundTag();
        research.levels().forEach(l::putInt);
        tag.put("levels", l);
        return tag;
    }

    private static Packets.ResearchState state(MinecraftServer server) {
        List<Lab> labs = FactoryLevel.labs(server);
        return Packets.ResearchState.of(get(server).research, labs.size(), labs.stream().mapToLong(Lab::strength).sum());
    }

    /** Labs change the research directly, so this compares it with what the players know. */
    private void sync(MinecraftServer server) {
        Packets.ResearchState now = state(server);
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
