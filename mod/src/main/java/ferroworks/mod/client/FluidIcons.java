package ferroworks.mod.client;

import ferroworks.mod.Ferroworks;
import ferroworks.mod.MachineRecipe;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Pictures of fluids and of recipes that have them. */
final class FluidIcons {
    private FluidIcons() {}

    /** @param kind "drop" for a picture of the fluid or "fill" for its surface */
    static ResourceLocation texture(String fluid, String kind) {
        return Ferroworks.id("textures/gui/fluid/" + fluid + "_" + kind + ".png");
    }

    /** What the recipe makes, and small in the corner what kind of fluid it needs, or what is taken apart or emptied. */
    static void recipe(GuiGraphics g, MachineRecipe r, int x, int y) {
        boolean empties = !r.results().isEmpty() && !r.fluidResults().isEmpty();
        if (!r.results().isEmpty() && !empties) g.renderItem(r.results().get(0).stack(), x, y);
        else g.blit(texture(r.fluidResults().get(0).name(), "drop"), x, y, 0, 0, 16, 16, 16, 16);
        String from = r.fluids().stream().map(MachineRecipe.Fluid::name).filter(n -> !n.equals("water")).findFirst().orElse(null);
        boolean sorts = (empties || r.category().equals("centrifuging")) && !r.ingredients().isEmpty();
        if (from == null && !sorts) return;
        g.pose().pushPose();
        if (sorts) {
            g.pose().translate(x + 9, y + 9, 100);
            g.pose().scale(0.5F, 0.5F, 0.5F);
            g.renderItem(r.ingredients().get(0).stack(), 0, 0);
            g.pose().popPose();
            return;
        }
        // In front of items, which are drawn with depth.
        g.pose().translate(0, 0, 200);
        g.blit(texture(from, "drop"), x + 9, y + 9, 8, 8, 0, 0, 16, 16, 16, 16);
        g.pose().popPose();
    }
}
