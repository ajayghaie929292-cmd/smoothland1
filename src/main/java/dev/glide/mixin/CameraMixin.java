package dev.glide.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Glides the first-person view over bumps, including the short drops when walking downhill. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Vec3 position;
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Unique private double glide$y;
    @Unique private long glide$time;

    @Inject(method = "setup", at = @At("TAIL"))
    private void glide$smooth(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                              float partial, CallbackInfo ci) {
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - glide$time) / 1.0e9);
        glide$time = now;
        double target = position.y;
        if (detached || entity.isPassenger() || Math.abs(target - glide$y) > 0.8) {
            glide$y = target;
            return;
        }
        // Never snap back: follow quickly in the air, gently on the ground.
        double rate = entity.onGround() ? 16 : 30;
        glide$y += (target - glide$y) * (1 - Math.exp(-rate * seconds));
        setPosition(position.x, glide$y, position.z);
    }
}
