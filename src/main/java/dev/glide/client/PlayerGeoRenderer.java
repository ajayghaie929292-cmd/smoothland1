package dev.glide.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

public final class PlayerGeoRenderer extends GeoReplacedEntityRenderer<AbstractClientPlayer, AnimatedPlayer> {
    public PlayerGeoRenderer(EntityRendererProvider.Context context, AnimatedPlayer animatable, boolean slim) {
        super(context, new PlayerGeoModel(slim), animatable);
        shadowRadius = 0.5f;
        withScale(0.9375f);
        addRenderLayer(new BlockAndItemGeoLayer<AnimatedPlayer>(this) {
            @Override
            protected ItemStack getStackForBone(GeoBone bone, AnimatedPlayer animated) {
                AbstractClientPlayer player = PlayerGeoRenderer.this.currentEntity;
                boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
                if (bone.getName().equals("right_item")) return rightMain ? player.getMainHandItem() : player.getOffhandItem();
                if (bone.getName().equals("left_item")) return rightMain ? player.getOffhandItem() : player.getMainHandItem();
                return null;
            }

            @Override
            protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, AnimatedPlayer animated) {
                return bone.getName().equals("right_item")
                        ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            }

            @Override
            protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, AnimatedPlayer animated,
                                              MultiBufferSource buffers, float partial, int light, int overlay) {
                pose.mulPose(Axis.XP.rotationDegrees(-90f));
                super.renderStackForBone(pose, bone, stack, animated, buffers, partial, light, overlay);
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(AnimatedPlayer animatable) {
        return currentEntity.getSkinTextureLocation();
    }
}
