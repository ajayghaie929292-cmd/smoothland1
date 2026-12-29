package dev.glide.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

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
        EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
        CoreGeoBone head = getAnimationProcessor().getBone("head");
        if (head != null && look != null) {
            head.setRotX(look.headPitch() * Mth.DEG_TO_RAD);
            head.setRotY(look.netHeadYaw() * Mth.DEG_TO_RAD);
        }
        Entity entity = state.getData(DataTickets.ENTITY);
        CoreGeoBone arm = getAnimationProcessor().getBone("right_arm");
        if (arm != null && entity instanceof AbstractClientPlayer player && player.attackAnim > 0) {
            arm.setRotX(Mth.sin(player.attackAnim * Mth.PI) * 1.5f);
        }
    }
}
