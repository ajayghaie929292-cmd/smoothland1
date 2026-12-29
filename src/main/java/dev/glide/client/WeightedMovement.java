package dev.glide.client;

import net.minecraft.client.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Gives the player momentum: speeds up and slows down over a few ticks. */
@Mod.EventBusSubscriber(modid = "nocubesglide", value = Dist.CLIENT)
public final class WeightedMovement {
    private static float forward, left;

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        Player player = event.getEntity();
        Input input = event.getInput();
        if (player.isPassenger() || player.getAbilities().flying || player.isInWater()
                || player.onClimbable() || player.isShiftKeyDown()) {
            forward = input.forwardImpulse;
            left = input.leftImpulse;
            return;
        }
        forward = ease(forward, input.forwardImpulse);
        left = ease(left, input.leftImpulse);
        input.forwardImpulse = forward;
        input.leftImpulse = left;
    }

    private static float ease(float now, float target) {
        // Stopping is quicker than starting, so ledges stay safe.
        float step = Math.abs(target) < Math.abs(now) ? 0.3f : 0.14f;
        return now + Math.max(-step, Math.min(step, target - now));
    }

    private WeightedMovement() {}
}
