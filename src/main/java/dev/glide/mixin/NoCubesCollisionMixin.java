package dev.glide.mixin;

import dev.glide.ShapeCache;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "io.github.cadiboo.nocubes.collision.CollisionHandler", remap = false)
public abstract class NoCubesCollisionMixin {
    @Inject(method = "getShapeOfSmoothBlockOrThrow", at = @At("HEAD"), cancellable = true, remap = false)
    private static void glide$read(boolean hasCollision, BlockState state, BlockGetter level, BlockPos pos,
                                   EntityCollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        Entity entity = context.getEntity();
        if (!hasCollision || entity == null || entity instanceof FallingBlockEntity) return;
        VoxelShape shape = ShapeCache.get(new ShapeCache.Key(pos.asLong(), entity instanceof Player),
                state, entity.level(), pos);
        if (shape != null) cir.setReturnValue(shape);
    }

    @Inject(method = "getShapeOfSmoothBlockOrThrow", at = @At("RETURN"), remap = false)
    private static void glide$store(boolean hasCollision, BlockState state, BlockGetter level, BlockPos pos,
                                    EntityCollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        Entity entity = context.getEntity();
        if (!hasCollision || entity == null || entity instanceof FallingBlockEntity) return;
        ShapeCache.put(new ShapeCache.Key(pos.asLong(), entity instanceof Player),
                state, entity.level(), pos, cir.getReturnValue());
    }
}
