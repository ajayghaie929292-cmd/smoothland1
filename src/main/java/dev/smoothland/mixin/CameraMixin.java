package dev.smoothland.mixin;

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

/** Glides the first-person view over the small steps instead of jerking up and down. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Vec3 position;
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Unique private double smoothland$y;
    @Unique private long smoothland$time;

    @Inject(method = "setup", at = @At("TAIL"))
    private void smoothland$glide(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                                  float partial, CallbackInfo ci) {
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - smoothland$time) / 1.0e9);
        smoothland$time = now;
        double target = position.y;
        if (detached || !entity.onGround() || Math.abs(target - smoothland$y) > 0.8) {
            smoothland$y = target;
            return;
        }
        smoothland$y += (target - smoothland$y) * (1 - Math.exp(-14 * seconds));
        setPosition(position.x, smoothland$y, position.z);
    }
}
