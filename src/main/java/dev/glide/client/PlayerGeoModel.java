package dev.glide.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/** Vanilla-style swing with knees, elbows and feet that follow the ground. */
public final class PlayerGeoModel extends GeoModel<AnimatedPlayer> {
    private final ResourceLocation geometry;

    public PlayerGeoModel(boolean slim) {
        geometry = new ResourceLocation("nocubesglide", slim ? "geo/player_slim.geo.json" : "geo/player.geo.json");
    }

    @Override
    public ResourceLocation getModelResource(AnimatedPlayer animatable) {
        return geometry;
    }

    @Override
    public ResourceLocation getTextureResource(AnimatedPlayer animatable) {
        return new ResourceLocation("textures/entity/player/wide/steve.png");
    }

    @Override
    public ResourceLocation getAnimationResource(AnimatedPlayer animatable) {
        return new ResourceLocation("nocubesglide", "animations/player.animation.json");
    }

    @Override
    public void setCustomAnimations(AnimatedPlayer animatable, long instanceId, AnimationState<AnimatedPlayer> state) {
        Entity entity = state.getData(DataTickets.ENTITY);
        if (!(entity instanceof AbstractClientPlayer player)) return;
        float partial = state.getPartialTick();
        float amount = Math.min(1f, player.walkAnimation.speed(partial));
        float phase = player.walkAnimation.position(partial) * 0.6662f;
        float cos = Mth.cos(phase), sin = Mth.sin(phase);
        float age = player.tickCount + partial;

        float rightThigh = -cos * 1.2f * amount, leftThigh = cos * 1.2f * amount;
        // A knee only bends while its leg travels forward.
        float rightKnee = -Math.max(0f, sin) * 1.1f * amount, leftKnee = -Math.max(0f, -sin) * 1.1f * amount;

        FootIK feet = FootIK.update(player, partial, rightThigh, leftThigh);
        // Lower the hips to the lower foot, then fold the other leg to stand on the higher one.
        float drop = Math.min(0f, Math.min(feet.right, feet.left));
        float pixels = 16f / 0.9375f;
        float rightFold = fold((feet.right - drop) * pixels), leftFold = fold((feet.left - drop) * pixels);

        float bob = Math.abs(sin) * 0.6f * amount;
        pose("root", 0, 0, 0, drop * pixels + bob);
        float lean = (player.isSprinting() ? 0.14f : 0.03f) * amount;
        pose("body", -lean, 0, 0, 0);

        EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (look != null) {
            pose("head", look.headPitch() * Mth.DEG_TO_RAD + lean, look.netHeadYaw() * Mth.DEG_TO_RAD, 0, 0);
        }

        pose("right_leg", rightThigh + rightFold, 0, 0, 0);
        pose("left_leg", leftThigh + leftFold, 0, 0, 0);
        pose("right_shin", rightKnee - 2 * rightFold, 0, 0, 0);
        pose("left_shin", leftKnee - 2 * leftFold, 0, 0, 0);

        float breathe = Mth.cos(age * 0.09f) * 0.05f + 0.05f, sway = Mth.sin(age * 0.067f) * 0.05f;
        float rightArm = cos * amount + sway, leftArm = -cos * amount - sway;
        boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
        boolean rightHolds = !(rightMain ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
        boolean leftHolds = !(rightMain ? player.getOffhandItem() : player.getMainHandItem()).isEmpty();
        if (rightHolds) rightArm = rightArm * 0.5f + 0.3f;
        if (leftHolds) leftArm = leftArm * 0.5f + 0.3f;
        float swing = Mth.sin(Mth.sqrt(player.getAttackAnim(partial)) * Mth.PI) * 1.3f;
        if (rightMain) rightArm += swing; else leftArm += swing;

        pose("right_arm", rightArm, 0, breathe, 0);
        pose("left_arm", leftArm, 0, -breathe, 0);
        pose("right_forearm", 0.08f + Math.max(0f, rightArm) * 0.35f, 0, 0, 0);
        pose("left_forearm", 0.08f + Math.max(0f, leftArm) * 0.35f, 0, 0, 0);
    }

    /** Thigh angle that makes a two-part 6+6 pixel leg this much shorter. */
    private static float fold(float shorten) {
        return (float) Math.acos((12f - Mth.clamp(shorten, 0f, 7f)) / 12f);
    }

    private void pose(String name, float x, float y, float z, float lift) {
        CoreGeoBone bone = getAnimationProcessor().getBone(name);
        if (bone == null) return;
        bone.setRotX(x);
        bone.setRotY(y);
        bone.setRotZ(z);
        bone.setPosY(lift);
    }
}
