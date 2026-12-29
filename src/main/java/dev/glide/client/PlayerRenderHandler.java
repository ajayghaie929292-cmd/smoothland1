package dev.glide.client;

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

/** Swaps in the jointed model while standing, walking or running. */
@Mod.EventBusSubscriber(modid = "nocubesglide", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PlayerRenderHandler {
    private static PlayerGeoRenderer wide, slim;
    private static boolean listening;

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
        // Anything the new model can't show yet stays vanilla.
        if (player.getPose() != Pose.STANDING || player.isPassenger() || player.isInvisible() || player.isSpectator()
                || player.isDeadOrDying() || player.isUsingItem()) return;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ARMOR && !player.getItemBySlot(slot).isEmpty()) return;
        }
        float partial = event.getPartialTick();
        PlayerGeoRenderer renderer = "slim".equals(player.getModelName()) ? slim : wide;
        renderer.render(player, Mth.lerp(partial, player.yRotO, player.getYRot()), partial,
                event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        event.setCanceled(true);
    }
}
