package dev.glide.mixin;

import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NoCubes glues many tiny boxes together and tidies the whole shape after every single one.
 * Here the boxes are rounded to a 1/8 grid and the shape is tidied once, at the end.
 */
@Pseudo
@Mixin(targets = "io.github.cadiboo.nocubes.collision.CollisionHandler", remap = false)
public abstract class NoCubesShapeMixin {
    @Redirect(method = "lambda$getShapeOfSmoothBlockOrThrow$0", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/phys/shapes/Shapes;box(DDDDDD)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private static VoxelShape glide$gridBox(double x0, double y0, double z0, double x1, double y1, double z1) {
        return Shapes.box(Math.floor(x0 * 8) / 8, Math.floor(y0 * 8) / 8, Math.floor(z0 * 8) / 8,
                Math.ceil(x1 * 8) / 8, Math.ceil(y1 * 8) / 8, Math.ceil(z1 * 8) / 8);
    }

    @Redirect(method = "lambda$getShapeOfSmoothBlockOrThrow$0", remap = false, at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/phys/shapes/Shapes;join(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private static VoxelShape glide$joinOnly(VoxelShape a, VoxelShape b, BooleanOp op) {
        return Shapes.joinUnoptimized(a, b, op);
    }

    @Inject(method = "getShapeOfSmoothBlockOrThrow", at = @At("RETURN"), cancellable = true, remap = false)
    private static void glide$tidyOnce(boolean hasCollision, BlockState state, BlockGetter level, BlockPos pos,
                                       EntityCollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        cir.setReturnValue(cir.getReturnValue().optimize());
    }
}
