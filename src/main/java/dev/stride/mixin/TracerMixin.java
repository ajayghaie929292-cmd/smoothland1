package dev.stride.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TaCZ places your own tracers to suit its first-person hands. Behind the shoulder or with a first-person
 * body they start at the camera instead and fill the screen as coloured sheets, so those are not drawn.
 * Other players' tracers, and yours with TaCZ's normal hands, are left alone.
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.renderer.entity.EntityBulletRenderer", remap = false)
public class TracerMixin {
    @Inject(method = "renderTracerAmmo", at = @At("HEAD"), cancellable = true, require = 0)
    private void stride$hideOwnTracer(@Coerce Entity bullet, float[] color, float partial, PoseStack pose,
                                      int light, CallbackInfo info) {
        Minecraft game = Minecraft.getInstance();
        if (bullet instanceof Projectile shot && shot.getOwner() == game.player
                && (!game.options.getCameraType().isFirstPerson() || ModList.get().isLoaded("firstperson"))) {
            info.cancel();
        }
    }
}
