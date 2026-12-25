package ferroworks.mod.client;

import ferroworks.core.Research;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.research.Technology;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** The technology in work, in the upper left corner while playing. */
final class ResearchLine {
    private ResearchLine() {}

    private static final int WIDTH = 100;

    static void register(RegisterGuiLayersEvent e) {
        e.registerBelow(VanillaGuiLayers.CHAT, Ferroworks.id("research"), ResearchLine::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Research r = ClientFactory.INSTANCE.research;
        Research.Tech t = r.current();
        if (t == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || !ClientOptions.RESEARCH_LINE.get()) return;
        Font font = mc.font;
        long done = r.progress().getOrDefault(t.name(), 0L), total = r.total(t);
        Component title = Technology.title(r, t);
        int w = Math.max(WIDTH, 24 + font.width(title)), x = 4, y = 4;
        g.fill(x, y, x + w, y + 24, 0x90101010);
        g.renderItem(new ItemStack(ResearchScreen.icon(t.name())), x + 2, y + 2);
        g.drawString(font, title, x + 21, y + 2, 0xFFFFFF);
        String left = ClientFactory.INSTANCE.strength == 0 ? done * 100 / total + "%" : done * 100 / total + "%, " + NodeScreen.duration(ClientFactory.INSTANCE.secondsFor(t));
        g.drawString(font, left, x + 21, y + 11, 0xB8C0C8);
        g.fill(x, y + 22, x + w, y + 24, 0xFF303030);
        g.fill(x, y + 22, x + (int) (w * done / total), y + 24, 0xFF6FCF75);
    }
}
