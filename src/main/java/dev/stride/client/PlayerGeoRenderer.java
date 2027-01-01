package dev.stride.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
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
                // Both hands are on the ledge.
                if (!PlayerRenderHandler.preview && MotionState.get(player).hang > 0.5f) return null;
                if (FirstPersonBody.drawing(player) && FirstPersonBody.vanillaHands()) return null;
                // Like TaCZ itself, show nothing in the other hand while a gun is out.
                if (MotionState.get(player).gun.kind > 0 && !bone.getName().equals(rightMain ? "right_item" : "left_item")) return null;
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
                // Pass the real player, so bows, crossbows and shields show their in-use models.
                AbstractClientPlayer player = PlayerGeoRenderer.this.currentEntity;
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(-90f));
                if (!PlayerRenderHandler.preview && bone.getName().equals(
                        player.getMainArm() == HumanoidArm.RIGHT ? "right_item" : "left_item")) {
                    GunHold.aim(pose, MotionState.get(player), FirstPersonBody.drawing(player));
                }
                Tacz.drawingFor(player);
                Minecraft.getInstance().getItemRenderer().renderStatic(player, stack,
                        getTransformTypeForStack(bone, stack, animated), bone.getName().equals("left_item"),
                        pose, buffers, player.level(), light, OverlayTexture.NO_OVERLAY, player.getId());
                Tacz.drawingFor(null);
                pose.popPose();
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(AnimatedPlayer animatable) {
        return currentEntity.getSkinTextureLocation();
    }
}
