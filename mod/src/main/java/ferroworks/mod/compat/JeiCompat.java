package ferroworks.mod.compat;

import ferroworks.core.Research;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.MachineRecipe;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.client.NodeScreen;
import ferroworks.mod.link.FluidNames;
import ferroworks.mod.menu.NodeMenu;
import ferroworks.mod.research.ResearchedRecipe;
import ferroworks.mod.research.Technology;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Shows the recipes of all machines in JEI. Its + button sets the machine and fills it from the inventory. */
@JeiPlugin
public final class JeiCompat implements IModPlugin {
    /** One page for each kind of machine, by the category of its recipes. */
    private static final Map<String, RecipeType<RecipeHolder<MachineRecipe>>> TYPES = new LinkedHashMap<>();

    static {
        for (String c : List.of("crafting", "smelting", "alloying", "oil_processing", "chemistry", "centrifuging")) {
            TYPES.put(c, RecipeType.createRecipeHolderType(Ferroworks.id(c)));
        }
    }

    @Override
    public ResourceLocation getPluginUid() {
        return Ferroworks.id("recipes");
    }

    private static List<MachineBlock> machines(String category) {
        return Content.MACHINES.values().stream().map(b -> (MachineBlock) b.get()).filter(b -> category.equals(b.proto.category())).toList();
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration r) {
        TYPES.forEach((name, type) -> r.addRecipeCategories(new Category(name, type, r.getJeiHelpers().getGuiHelper())));
    }

    @Override
    public void registerRecipes(IRecipeRegistration r) {
        List<RecipeHolder<MachineRecipe>> all = Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(Content.RECIPE_TYPE.get()).stream()
                .filter(h -> h.value().usable()).sorted(Comparator.comparing(RecipeHolder::id)).toList();
        TYPES.forEach((name, type) -> r.addRecipes(type, all.stream().filter(h -> h.value().category().equals(name)).toList()));
        // Pages that explain deposits, the sides of refineries and chemical plants, and the joining wrench.
        for (String deposit : List.of("iron", "copper", "coal", "stone", "tin", "uranium")) info(r, deposit + "_deposit", "deposit");
        info(r, "oil_refinery", "ports");
        info(r, "chemical_plant", "ports");
        info(r, "joining_wrench", "wrench");
        for (String item : List.of("red_wire", "green_wire", "constant_combinator", "arithmetic_combinator", "decider_combinator")) info(r, item, "circuit");
        for (String item : List.of("rail", "train_stop", "locomotive", "cargo_wagon", "fluid_wagon")) info(r, item, "railway");
        info(r, "rail_signal", "rail_signal");
        for (String item : List.of("rocket_silo", "rocket_control_unit", "satellite", "space_science_pack")) info(r, item, "rocket_silo");
        for (String deposit : List.of("nether_quartz_deposit", "brimstone_deposit", "ancient_debris_vein")) info(r, deposit, "nether_outpost");
        for (String item : List.of("void_crystal_deposit", "void_crystal")) info(r, item, "end_outpost");
    }

    private static void info(IRecipeRegistration r, String item, String text) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(Ferroworks.id(item)));
        if (!stack.isEmpty()) r.addIngredientInfo(stack, VanillaTypes.ITEM_STACK, Component.translatable("jei.ferroworks.info." + text));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        TYPES.forEach((name, type) -> machines(name).forEach(m -> r.addRecipeCatalyst(m, type)));
        // Our furnaces also take whatever ordinary ones do.
        machines(MachineRecipe.SMELTING).forEach(m -> r.addRecipeCatalyst(m, RecipeTypes.SMELTING));
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration r) {
        TYPES.forEach((name, type) -> r.addRecipeTransferHandler(new Setter(type, r.getTransferHelper()), type));
    }

    /** Clicking the progress bar of a machine opens its recipes. */
    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration r) {
        r.addGuiContainerHandler(NodeScreen.class, new IGuiContainerHandler<>() {
            @Override
            public Collection<IGuiClickableArea> getGuiClickableAreas(NodeScreen s, double x, double y) {
                Rect2i bar = s.progressBar();
                RecipeType<?> type = TYPES.get(s.getMenu().proto.category());
                if (bar == null || type == null) return List.of();
                return List.of(IGuiClickableArea.createBasic(bar.getX(), bar.getY() - 5, bar.getWidth(), bar.getHeight() + 10, type));
            }

            /** The list of upgrades is next to the window. */
            @Override
            public List<Rect2i> getGuiExtraAreas(NodeScreen s) {
                return s.sides();
            }
        });
        // Items can be dragged from the list into the filter of an inserter and into the requests of a logistic chest.
        r.addGhostIngredientHandler(NodeScreen.class, new IGhostIngredientHandler<>() {
            @Override
            public <I> List<Target<I>> getTargetsTyped(NodeScreen s, ITypedIngredient<I> what, boolean start) {
                ItemStack stack = what.getItemStack().orElse(ItemStack.EMPTY);
                List<Target<I>> to = new ArrayList<>();
                if (stack.isEmpty()) return to;
                if (s.filterArea() != null) to.add(target(s.filterArea(), () -> s.setFilter(stack.getItem())));
                List<Rect2i> places = s.places();
                for (int i = 0; i < places.size(); i++) {
                    int place = i;
                    to.add(target(places.get(i), () -> s.put(place, stack.getItem())));
                }
                return to;
            }

            private static <I> Target<I> target(Rect2i area, Runnable then) {
                return new Target<>() {
                    @Override
                    public Rect2i getArea() {
                        return area;
                    }

                    @Override
                    public void accept(I dropped) {
                        then.run();
                    }
                };
            }

            @Override
            public void onComplete() {}
        });
    }

    private static final class Category implements IRecipeCategory<RecipeHolder<MachineRecipe>> {
        private static final int CELL = JeiLayout.CELL, ARROW = JeiLayout.ARROW;
        /** Categories with recipes of more than four inputs or outputs use two rows of slots. */
        private final boolean tall;

        private final String name;
        private final RecipeType<RecipeHolder<MachineRecipe>> type;
        private final IDrawable icon;

        Category(String name, RecipeType<RecipeHolder<MachineRecipe>> type, IGuiHelper gui) {
            this.name = name;
            this.type = type;
            icon = gui.createDrawableItemStack(new ItemStack(machines(name).get(0)));
            // Without a world yet, only the assembling recipes are known to have more than four inputs.
            tall = Minecraft.getInstance().level == null ? name.equals("crafting") : Minecraft.getInstance().level.getRecipeManager().getAllRecipesFor(Content.RECIPE_TYPE.get()).stream()
                    .map(RecipeHolder::value).filter(r -> r.usable() && name.equals(r.category()))
                    .anyMatch(r -> JeiLayout.tall(r.ingredients().size() + r.fluids().size(), r.results().size() + r.fluidResults().size()));
        }

        @Override
        public RecipeType<RecipeHolder<MachineRecipe>> getRecipeType() {
            return type;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("recipes.ferroworks." + name);
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return JeiLayout.WIDTH;
        }

        @Override
        public int getHeight() {
            return tall ? JeiLayout.TALL : JeiLayout.HEIGHT;
        }

        @Override
        public ResourceLocation getRegistryName(RecipeHolder<MachineRecipe> r) {
            return r.id();
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder b, RecipeHolder<MachineRecipe> holder, IFocusGroup focus) {
            MachineRecipe r = holder.value();
            // What goes in ends at the arrow, what comes out begins behind it. More than four wrap into two rows.
            int inputs = r.ingredients().size() + r.fluids().size(), outputs = r.results().size() + r.fluidResults().size();
            int i = 0;
            for (MachineRecipe.Part p : r.ingredients()) {
                JeiLayout.Slot at = JeiLayout.input(i++, inputs, tall);
                item(b.addSlot(RecipeIngredientRole.INPUT, at.x() + 1, at.y() + 1), p);
            }
            for (MachineRecipe.Fluid p : r.fluids()) {
                JeiLayout.Slot at = JeiLayout.input(i++, inputs, tall);
                fluid(b.addSlot(RecipeIngredientRole.INPUT, at.x() + 1, at.y() + 1), p);
            }
            i = 0;
            for (MachineRecipe.Part p : r.results()) {
                JeiLayout.Slot at = JeiLayout.output(i++, outputs, tall);
                IRecipeSlotBuilder slot = b.addSlot(RecipeIngredientRole.OUTPUT, at.x() + 1, at.y() + 1);
                item(slot, p);
                if (!p.percent().isEmpty()) slot.addRichTooltipCallback((v, lines) -> lines.add(Component.literal(p.percent())));
            }
            for (MachineRecipe.Fluid p : r.fluidResults()) {
                JeiLayout.Slot at = JeiLayout.output(i++, outputs, tall);
                fluid(b.addSlot(RecipeIngredientRole.OUTPUT, at.x() + 1, at.y() + 1), p);
            }
        }

        private static void item(IRecipeSlotBuilder slot, MachineRecipe.Part p) {
            slot.setStandardSlotBackground().addItemStacks(p.items().stream().map(i -> new ItemStack(i, p.count())).toList());
        }

        private static void fluid(IRecipeSlotBuilder slot, MachineRecipe.Fluid p) {
            slot.setStandardSlotBackground().setFluidRenderer(p.amount(), false, 16, 16).addFluidStack(FluidNames.own(p.name()), p.amount());
        }

        /** The newer ways to draw the arrow are missing in older versions of JEI for this version of the game. */
        @SuppressWarnings("removal")
        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder b, RecipeHolder<MachineRecipe> r, IFocusGroup focus) {
            b.addAnimatedRecipeArrow(Math.max(1, Math.round(r.value().seconds() * 20))).setPosition(ARROW, JeiLayout.arrowY(tall));
            int text = JeiLayout.textY(tall);
            b.addText(Component.translatable("message.ferroworks.recipe", String.format(Locale.ROOT, "%.1f", r.value().seconds())), getWidth(), 10)
                    .setPosition(0, text).setColor(0xFF606060);
            Research.Tech t = ResearchedRecipe.needed(Minecraft.getInstance().level, r);
            if (t != null) {
                b.addText(Component.translatable("message.ferroworks.recipe.after", Technology.title(t.name())), getWidth(), 10)
                        .setPosition(0, text + 11).setColor(0xFFB03030);
            }
        }
    }

    private record Setter(RecipeType<RecipeHolder<MachineRecipe>> type, IRecipeTransferHandlerHelper help)
            implements IRecipeTransferHandler<NodeMenu, RecipeHolder<MachineRecipe>> {
        @Override
        public Class<NodeMenu> getContainerClass() {
            return NodeMenu.class;
        }

        @Override
        public Optional<MenuType<NodeMenu>> getMenuType() {
            return Optional.of(Content.MENU.get());
        }

        @Override
        public RecipeType<RecipeHolder<MachineRecipe>> getRecipeType() {
            return type;
        }

        @SuppressWarnings("removal")
        @Override
        public IRecipeTransferError transferRecipe(NodeMenu menu, RecipeHolder<MachineRecipe> r, IRecipeSlotsView slots, Player player,
                                                   boolean all, boolean now) {
            int i = 0;
            while (i < menu.recipes.size() && !menu.recipes.get(i).id().equals(r.id())) i++;
            if (i == menu.recipes.size()) return help.createUserErrorWithTooltip(Component.translatable("message.ferroworks.recipe.other"));
            Research.Tech t = ResearchedRecipe.needed(player.level(), r);
            if (t != null) return help.createUserErrorWithTooltip(Component.translatable("message.ferroworks.recipe.needs", Technology.title(t.name())));
            if (now) Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, menu.fillButton(i, all));
            return null;
        }
    }
}
