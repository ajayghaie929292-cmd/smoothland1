package dev.stride.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Swaps in the jointed model while standing, walking, running or sneaking. */
@Mod.EventBusSubscriber(modid = "stride", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PlayerRenderHandler {
    private static PlayerGeoRenderer wide, slim;
    private static boolean listening;
    static boolean preview;

    @SubscribeEvent
    public static void onLayers(EntityRenderersEvent.AddLayers event) {
        AnimatedPlayer animatable = new AnimatedPlayer();
        wide = new PlayerGeoRenderer(event.getContext(), animatable, false);
        slim = new PlayerGeoRenderer(event.getContext(), animatable, true);
        if (!listening) {
            MinecraftForge.EVENT_BUS.addListener(PlayerRenderHandler::onRender);
            listening = true;
        }
    }

    private static void onRender(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        if (Scope.looking() && player == net.minecraft.client.Minecraft.getInstance().getCameraEntity()
                && event.getPartialTick() != 1.0f) {
            event.setCanceled(true);
            return;
        }
        // Anything the new model can't show yet stays vanilla.
        Pose pose = player.getPose();
        if ((pose != Pose.STANDING && pose != Pose.CROUCHING) || player.isPassenger() || player.isInvisible()
                || player.isSpectator() || player.isDeadOrDying()) return;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ARMOR && !player.getItemBySlot(slot).isEmpty()) return;
        }
        float partial = event.getPartialTick();
        PlayerGeoRenderer renderer = "slim".equals(player.getModelName()) ? slim : wide;
        float body = player.yBodyRot, bodyBefore = player.yBodyRotO;
        float head = player.yHeadRot, headBefore = player.yHeadRotO;
        // Inventory and other GUI previews draw with a whole tick and pose the player themselves.
        preview = partial == 1.0f;
        if (!preview) {
            MotionState motion = MotionState.update(player, partial);
            // A first-person body is placed behind the camera along the game's own body angle, so keep it.
            if (!FirstPersonBody.drawing(player)) {
                player.yBodyRot = player.yBodyRotO = motion.facing;
                player.yHeadRot = player.yHeadRotO = motion.facing + motion.headYaw;
            }
        }
        event.getPoseStack().pushPose();
        // Vanilla lowers a sneaking player; this model bends instead, so undo that.
        if (player.isCrouching()) event.getPoseStack().translate(0, 0.125, 0);
        GunHold.capture(event.getPoseStack());
        renderer.render(player, Mth.lerp(partial, player.yRotO, player.getYRot()), partial,
                event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        event.getPoseStack().popPose();
        player.yBodyRot = body;
        player.yBodyRotO = bodyBefore;
        player.yHeadRot = head;
        player.yHeadRotO = headBefore;
        event.setCanceled(true);
    }
}
