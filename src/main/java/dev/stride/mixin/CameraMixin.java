package dev.stride.mixin;

import dev.stride.client.Locomotion;
import net.minecraft.client.Camera;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Glides the first-person view over bumps, and looks over the shoulder in third person. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Vec3 position;
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void move(double distance, double up, double left);

    @Unique private double stride$y;
    @Unique private long stride$time;

    @Inject(method = "setup", at = @At("TAIL"))
    private void stride$smooth(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                              float partial, CallbackInfo ci) {
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - stride$time) / 1.0e9);
        stride$time = now;
        double target = position.y;
        if (detached || entity.isPassenger() || Math.abs(target - stride$y) > 0.8) {
            stride$y = target;
            if (detached && !mirrored && Locomotion.enabled()) {
                // Over the right shoulder, pulled back in if a wall is in the way.
                Vec3 centred = position;
                move(0, 0, -0.6);
                // Aiming a TaCZ gun: slide in close beside the head, looking along the top of the gun.
                float aim = entity instanceof AbstractClientPlayer player ? Locomotion.gunAim(player) : 0;
                if (aim > 0) {
                    Vec3 far = position;
                    centred = entity.getEyePosition(partial);
                    setPosition(centred.x, centred.y, centred.z);
                    move(-0.9, 0.12, -0.42);
                    Vec3 near = position;
                    setPosition(far.x + (near.x - far.x) * aim, far.y + (near.y - far.y) * aim,
                            far.z + (near.z - far.z) * aim);
                }
                HitResult hit = level.clip(new ClipContext(centred, position, ClipContext.Block.VISUAL,
                        ClipContext.Fluid.NONE, entity));
                if (hit.getType() != HitResult.Type.MISS) {
                    Vec3 safe = centred.add(hit.getLocation().subtract(centred).scale(0.6));
                    setPosition(safe.x, safe.y, safe.z);
                }
            }
            return;
        }
        // Never snap back: follow quickly in the air, gently on the ground.
        double rate = entity.onGround() ? 16 : 30;
        stride$y += (target - stride$y) * (1 - Math.exp(-rate * seconds));
        setPosition(position.x, stride$y, position.z);
    }
}
