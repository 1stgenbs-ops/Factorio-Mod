package ferroworks.mod.link;

import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Translates between the fluids of the factory and those of Minecraft. The steam or oil of another mod counts as ours
 * when both carry the same common tag, such as {@code c:steam}.
 */
public final class FluidNames {
    private FluidNames() {}

    /** Fluids that carry one of our common tags, but are worth less or more than ours. */
    private static final TagKey<Fluid> NOT_OURS = TagKey.create(Registries.FLUID, Ferroworks.id("not_ours"));

    /** For each fluid of the factory all that stand for it, our own first. */
    private static Map<String, List<Fluid>> known = Map.of();
    private static Map<Fluid, String> names = Map.of();

    /** Reads the tags. Called whenever they may have changed. */
    public static void refresh() {
        Map<String, List<Fluid>> all = new HashMap<>();
        Map<Fluid, String> back = new HashMap<>();
        for (String name : Content.FLUIDS) {
            List<Fluid> list = new ArrayList<>(List.of(own(name)));
            if (!name.equals("water")) {
                for (Holder<Fluid> h : BuiltInRegistries.FLUID.getTagOrEmpty(tag(name))) {
                    Fluid f = h.value();
                    if (!list.contains(f) && !h.is(NOT_OURS) && f.isSource(f.defaultFluidState())) list.add(f);
                }
            }
            all.put(name, list);
            for (Fluid f : list) back.putIfAbsent(f, name);
        }
        known = all;
        names = back;
    }

    private static TagKey<Fluid> tag(String name) {
        return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", name));
    }

    public static Fluid own(String name) {
        return name.equals("water") ? Fluids.WATER : Content.PIPE_FLUIDS.get(name).get();
    }

    static List<Fluid> all(String name) {
        return known.getOrDefault(name, List.of());
    }

    /** The name in the factory, or null for a fluid that it does not know. */
    public static String of(FluidStack s) {
        return s.isEmpty() || !s.isComponentsPatchEmpty() ? null : names.get(s.getFluid());
    }
}
