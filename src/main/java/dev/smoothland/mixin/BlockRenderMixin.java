package dev.smoothland.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.smoothland.Shape;
import dev.smoothland.Terrain;
import dev.smoothland.client.TerrainRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockRenderDispatcher.class)
public abstract class BlockRenderMixin {
    // Forge's own overload has no obfuscated name, hence remap = false.
    private static final String TARGET = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;Lnet/minecraftforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V";

    @Inject(method = TARGET, at = @At("HEAD"), cancellable = true, remap = false)
    private void smoothland$terrain(BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
                                    VertexConsumer out, boolean cull, RandomSource random, ModelData data,
                                    RenderType type, CallbackInfo ci) {
        if (!(level instanceof RenderChunkRegion)) return;

        if (state.getBlock() instanceof BushBlock) {
            boolean upper = state.getBlock() instanceof DoublePlantBlock
                    && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER;
            // Pushed here; the RETURN hook below pops it again.
            pose.pushPose();
            pose.translate(0, TerrainRenderer.plantOffset(level, upper ? pos.below() : pos), 0);
            return;
        }
        if (!Terrain.isNatural(state)) return;
        Shape.Cells cells = Terrain.cells(level);
        if (!Shape.isSurface(cells, pos.getX(), pos.getY(), pos.getZ())) return;

        // A model can be drawn in several layers; emit our mesh only once.
        random.setSeed(state.getSeed(pos));
        var types = Minecraft.getInstance().getBlockRenderer().getBlockModel(state)
                .getRenderTypes(state, random, data);
        var it = types.iterator();
        if (type == null || (it.hasNext() && it.next() == type)) {
            TerrainRenderer.render(state, pos, level, pose, out, random, data,
                    Shape.corners(cells, pos.getX(), pos.getY(), pos.getZ()));
        }
        ci.cancel();
    }

    @Inject(method = TARGET, at = @At("RETURN"), remap = false)
    private void smoothland$popPlant(BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
                                     VertexConsumer out, boolean cull, RandomSource random, ModelData data,
                                     RenderType type, CallbackInfo ci) {
        if (level instanceof RenderChunkRegion && state.getBlock() instanceof BushBlock) pose.popPose();
    }
}
