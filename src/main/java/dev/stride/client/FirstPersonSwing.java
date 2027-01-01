package dev.stride.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.stride.Poser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Slashes, chops and digs for the held item in first person. Everything else stays vanilla. */
@Mod.EventBusSubscriber(modid = "stride", value = Dist.CLIENT)
public final class FirstPersonSwing {
    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player != null && LedgeGrab.hanging) {
            event.setCanceled(true);
            return;
        }
        if (player == null) return;
        float progress = MotionState.attack(player, event.getPartialTick());
        ItemStack stack = event.getItemStack();
        if (progress <= 0 || stack.isEmpty() || player.isScoping() || player.isAutoSpinAttack()
                || player.isUsingItem() && player.getUsedItemHand() == event.getHand()) return;
        MotionState motion = MotionState.get(player);
        Poser.Swing swing = motion.swingKind;
        if (swing == Poser.Swing.USE || motion.swingHand != event.getHand()) return;

        boolean right = (event.getHand() == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
        int side = right ? 1 : -1;
        float[] motion = Poser.firstPerson(swing, progress);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        // Vanilla's resting hand position, plus the swing.
        pose.translate(side * (0.56f + motion[0]), -0.52f - 0.6f * event.getEquipProgress() + motion[1],
                -0.72f + motion[2]);
        // Turned 45 degrees and back, like vanilla's swing, so the blade keeps its face to the camera.
        pose.mulPose(Axis.YP.rotationDegrees(side * (45 + motion[4])));
        pose.mulPose(Axis.ZP.rotationDegrees(side * motion[5]));
        pose.mulPose(Axis.XP.rotationDegrees(motion[3]));
        pose.mulPose(Axis.YP.rotationDegrees(side * -45));
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, stack,
                right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                !right, pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
        event.setCanceled(true);
    }
}
