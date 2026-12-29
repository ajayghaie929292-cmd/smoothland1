package dev.smoothland.mixin;

import dev.smoothland.Shape;
import dev.smoothland.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes living things walk on the slopes, using 4x4 small steps per block. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class CollisionMixin {
    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void smoothland$slope(BlockGetter ignored, BlockPos pos, CollisionContext context,
                                  CallbackInfoReturnable<VoxelShape> cir) {
        if (!(context instanceof EntityCollisionContext ec)) return;
        Entity entity = ec.getEntity();
        if (!(entity instanceof LivingEntity)) return;

        BlockState self = (BlockState) (Object) this;
        BlockGetter level = entity.level();
        Shape.Cells cells = Terrain.cells(level);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();

        if (Terrain.isNatural(self)) {
            if (Shape.isSurface(cells, x, y, z)) {
                cir.setReturnValue(smoothland$steps(Shape.corners(cells, x, y, z), 0f));
            }
        } else if ((self.isAir() || self.canBeReplaced()) && Shape.isSurface(cells, x, y - 1, z)) {
            // The part of a ramp that rises above its own block lives in the air cell above.
            float[] h = Shape.corners(cells, x, y - 1, z);
            if (h[0] > 1f || h[1] > 1f || h[2] > 1f || h[3] > 1f) {
                cir.setReturnValue(smoothland$steps(h, 1f));
            }
        }
    }

    private static VoxelShape smoothland$steps(float[] h, float base) {
        VoxelShape shape = Shapes.empty();
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 4; k++) {
                float top = Math.min(1f, Shape.heightAt(h, (i + 0.5f) / 4f, (k + 0.5f) / 4f) - base);
                if (top > 0f) {
                    shape = Shapes.or(shape, Shapes.box(i / 4.0, 0, k / 4.0, (i + 1) / 4.0, top, (k + 1) / 4.0));
                }
            }
        }
        return shape;
    }
}
