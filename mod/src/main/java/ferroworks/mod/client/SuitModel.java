package ferroworks.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.armor.Suit;
import ferroworks.mod.armor.SuitItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** An armour on somebody. It covers the whole body, and parts of it shine while there is energy. */
final class SuitModel extends HumanoidModel<LivingEntity> {
    private final List<ModelPart> limbs;
    /** Parts of the shape whose names begin with "glow". */
    private final List<ModelPart> lights;
    private boolean powered;

    SuitModel(ModelPart root) {
        super(root);
        limbs = List.of(head, body, rightArm, leftArm, rightLeg, leftLeg);
        lights = limbs.stream().flatMap(l -> java.util.stream.IntStream.range(0, 4).filter(i -> l.hasChild("glow" + i)).mapToObj(i -> l.getChild("glow" + i))).toList();
    }

    static ModelLayerLocation layer(Suit s) {
        return new ModelLayerLocation(Ferroworks.id(s.id()), "main");
    }

    @SuppressWarnings("unchecked")
    SuitModel wear(LivingEntity by, ItemStack stack, HumanoidModel<?> original) {
        ((HumanoidModel<LivingEntity>) original).copyPropertiesTo(this);
        setAllVisible(true);
        // Other armour can be worn with it, and is then seen instead.
        head.visible = by.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        rightLeg.visible = leftLeg.visible = by.getItemBySlot(EquipmentSlot.LEGS).isEmpty();
        powered = SuitItem.charge(stack).energy() > 0;
        return this;
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer to, int light, int overlay, int color) {
        for (ModelPart l : lights) l.visible = !powered;
        super.renderToBuffer(pose, to, light, overlay, color);
        if (!powered) return;
        for (ModelPart l : lights) l.visible = true;
        for (ModelPart limb : limbs) {
            if (!limb.visible) continue;
            pose.pushPose();
            limb.translateAndRotate(pose);
            for (int i = 0; i < 4; i++) if (limb.hasChild("glow" + i)) limb.getChild("glow" + i).render(pose, to, LightTexture.FULL_BRIGHT, overlay, color);
            pose.popPose();
        }
    }
}
