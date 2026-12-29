package dev.glide.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Heavier walk: forward lean, shoulder twist, banking in turns, calmer arms. */
@Mixin(HumanoidModel.class)
public abstract class WalkAnimationMixin {
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void glide$walk(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch,
                            CallbackInfo ci) {
        body.zRot = 0f;
        if (!(entity instanceof Player) || entity.isCrouching() || entity.isPassenger()
                || entity.isVisuallySwimming() || entity.isFallFlying()) return;
        float speed = Math.min(1f, amount);
        float step = Mth.cos(swing * 0.6662f);

        float lean = (entity.isSprinting() ? 0.22f : 0.08f) * speed;
        body.xRot += lean;
        rightLeg.z += 12f * Mth.sin(lean);
        leftLeg.z += 12f * Mth.sin(lean);

        body.yRot += step * 0.1f * speed;
        float turn = Mth.wrapDegrees(entity.yBodyRot - entity.yBodyRotO);
        body.zRot = Mth.clamp(turn * 0.006f, -0.08f, 0.08f) * speed;

        if (entity.attackAnim == 0f && entity.getMainHandItem().isEmpty() && entity.getOffhandItem().isEmpty()) {
            rightArm.xRot = rightArm.xRot * 0.7f + lean * 0.5f;
            leftArm.xRot = leftArm.xRot * 0.7f + lean * 0.5f;
            rightArm.zRot += 0.06f * speed;
            leftArm.zRot -= 0.06f * speed;
        }
    }
}
