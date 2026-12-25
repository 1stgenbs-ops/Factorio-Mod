package ferroworks.mod.robot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import ferroworks.mod.Content;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Holds many blueprints. The one that is open works as if the player had it in the hand, and the last page is always blank. */
public final class BookItem extends BlueprintItem {
    /** Most pages, and most blocks on all of them. */
    public static final int PAGES = 30, BLOCKS = 16_384;
    /** Most pages that a description lists. */
    private static final int LISTED = 9;

    /** @param name what the player has called it, or nothing */
    public record Page(String name, Blueprint print) {
        static final Codec<Page> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("name", "").forGetter(Page::name), Blueprint.CODEC.fieldOf("print").forGetter(Page::print)).apply(i, Page::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Page> STREAM = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Page::name, Blueprint.STREAM, Page::print, Page::new);

        Component title() {
            return name.isEmpty() ? holds(print) : Component.literal(name);
        }
    }

    /**
     * @param at     the page that is open. The blank one comes after all others
     * @param corner the first corner of what is about to be copied to the blank page
     */
    public record Book(List<Page> pages, int at, Optional<BlockPos> corner) {
        public static final Book EMPTY = new Book(List.of(), 0, Optional.empty());
        public static final Codec<Book> CODEC = RecordCodecBuilder.create(i -> i.group(
                Page.CODEC.sizeLimitedListOf(PAGES).optionalFieldOf("pages", List.of()).forGetter(Book::pages),
                Codec.INT.optionalFieldOf("at", 0).forGetter(Book::at),
                BlockPos.CODEC.optionalFieldOf("corner").forGetter(Book::corner)).apply(i, Book::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Book> STREAM = StreamCodec.composite(
                Page.STREAM.apply(ByteBufCodecs.list(PAGES)), Book::pages, ByteBufCodecs.VAR_INT, Book::at,
                ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Book::corner, Book::new);

        public Book {
            at = Math.clamp(at, 0, pages.size());
        }

        boolean isBlank() {
            return at == pages.size();
        }

        private int blocks() {
            return pages.stream().mapToInt(p -> p.print.blocks().size()).sum();
        }

        /** With one more page after the open one, or null when there is no room. The new page is open. */
        Book with(Page p) {
            if (pages.size() == PAGES || blocks() + p.print.blocks().size() > BLOCKS) return null;
            List<Page> now = new ArrayList<>(pages);
            now.add(p);
            return new Book(List.copyOf(now), pages.size(), Optional.empty());
        }

        /** Without the open page. */
        Book without() {
            List<Page> now = new ArrayList<>(pages);
            now.remove(at);
            return new Book(List.copyOf(now), at, Optional.empty());
        }
    }

    public BookItem(Properties properties) {
        super(properties);
    }

    public static Book of(ItemStack s) {
        return s.getOrDefault(Robots.BOOK_DATA.get(), Book.EMPTY);
    }

    private static void put(ItemStack s, Book b) {
        s.set(Robots.BOOK_DATA.get(), b);
    }

    /** The open page. */
    public static Blueprint print(ItemStack s) {
        Book b = of(s);
        return b.isBlank() ? new Blueprint(b.corner, BlockPos.ZERO, List.of(), 0, List.of()) : b.pages.get(b.at).print;
    }

    /** Changes the open page. Something on the blank page becomes a new one, and an empty blueprint takes the page out. */
    public static boolean set(ItemStack s, Blueprint print) {
        Book b = of(s), now;
        if (print.blocks().isEmpty()) {
            now = b.isBlank() ? new Book(b.pages, b.at, print.corner()) : b.without();
        } else if (b.isBlank()) {
            now = b.with(new Page("", print));
        } else {
            List<Page> pages = new ArrayList<>(b.pages);
            pages.set(b.at, new Page(pages.get(b.at).name, print));
            now = new Book(List.copyOf(pages), b.at, Optional.empty());
        }
        put(s, now == null ? new Book(b.pages, b.at, Optional.empty()) : now);
        return now != null;
    }

    /** Opens another page, going round at both ends. */
    public static void leaf(ItemStack s, int by, Player player) {
        Book b = of(s);
        int n = b.pages.size() + 1, at = Math.floorMod(b.at + by, n);
        put(s, new Book(b.pages, at, Optional.empty()));
        player.displayClientMessage(at == b.pages.size() ? Component.translatable("message.ferroworks.book.blank")
                : Component.translatable("message.ferroworks.book.page", at + 1, b.pages.size(), b.pages.get(at).title()), true);
        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, net.minecraft.sounds.SoundSource.PLAYERS, 0.7F, 1);
    }

    // ---- In an inventory ----

    /** Adds a blueprint and returns whether there was room. */
    private static boolean add(ItemStack book, ItemStack blueprint, Player player) {
        if (blueprint.getItem() instanceof BookItem || !(blueprint.getItem() instanceof BlueprintItem) || get(blueprint).blocks().isEmpty()) return false;
        Component name = blueprint.get(DataComponents.CUSTOM_NAME);
        Book now = of(book).with(new Page(name == null ? "" : name.getString(), get(blueprint)));
        if (now == null) return false;
        put(book, now);
        blueprint.shrink(1);
        player.playSound(SoundEvents.BOOK_PUT, 0.8F, 1);
        return true;
    }

    /** Takes the open page out as a blueprint. */
    private static ItemStack tear(ItemStack book, Player player) {
        Book b = of(book);
        if (b.isBlank()) return ItemStack.EMPTY;
        ItemStack s = new ItemStack(Content.BLUEPRINT.get());
        Page p = b.pages.get(b.at);
        BlueprintItem.set(s, p.print);
        if (!p.name.isEmpty()) s.set(DataComponents.CUSTOM_NAME, Component.literal(p.name));
        put(book, b.without());
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8F, 1);
        return s;
    }

    /** Right-click with a blueprint puts it in, right-click with nothing takes the open page out. */
    @Override
    public boolean overrideOtherStackedOnMe(ItemStack book, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess held) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (!other.isEmpty()) return add(book, other, player);
        ItemStack page = tear(book, player);
        if (page.isEmpty()) return false;
        held.set(page);
        return true;
    }

    /** Right-click with the book on a blueprint picks it up, on an empty slot it puts the open page down. */
    @Override
    public boolean overrideStackedOnOther(ItemStack book, Slot slot, ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player)) return false;
        if (slot.hasItem()) {
            if (!add(book, slot.getItem(), player)) return false;
            slot.setChanged();
            return true;
        }
        if (!slot.mayPlace(new ItemStack(Content.BLUEPRINT.get()))) return false;
        ItemStack page = tear(book, player);
        if (page.isEmpty()) return false;
        slot.setByPlayer(page);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Book b = of(s);
        int from = Math.clamp(b.at - LISTED / 2, 0, Math.max(0, b.pages.size() - LISTED));
        for (int i = from; i < Math.min(b.pages.size(), from + LISTED); i++) {
            lines.add(Component.literal(i == b.at ? "▶ " : "   ").append(b.pages.get(i).title()).withStyle(i == b.at ? ChatFormatting.WHITE : ChatFormatting.BLUE));
        }
        if (b.pages.size() > LISTED) lines.add(Component.translatable("message.ferroworks.book.pages", b.pages.size()).withStyle(ChatFormatting.DARK_GRAY));
        for (String line : new String[]{"put", "turn", b.isBlank() ? "copy" : "use"}) {
            lines.add(Component.translatable("message.ferroworks.book.help." + line).withStyle(ChatFormatting.GRAY));
        }
    }
}
