package dev.smoothland.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.smoothland.Shape;
import dev.smoothland.Terrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;

import java.util.List;

public final class TerrainRenderer {
    public static void render(BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
                              VertexConsumer out, RandomSource random, ModelData data, float[] h) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        random.setSeed(state.getSeed(pos));
        List<BakedQuad> up = model.getQuads(state, Direction.UP, random, data, null);
        TextureAtlasSprite top = up.isEmpty() ? model.getParticleIcon(data) : up.get(0).getSprite();

        int tint = 0xFFFFFF;
        if (!up.isEmpty() && up.get(0).isTinted()) {
            tint = Minecraft.getInstance().getBlockColors().getColor(state, level, pos, up.get(0).getTintIndex());
        }
        boolean grass = state.is(Blocks.GRASS_BLOCK);
        Matrix4f m = pose.last().pose();
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();

        // Grass: one texture stretched over 2x2 blocks, so patches look bigger and repeat less.
        float scale = grass ? 8f : 16f;
        float u0 = grass ? (pos.getX() & 1) * 8f : 0f;
        float v0 = grass ? (pos.getZ() & 1) * 8f : 0f;

        float slope = Math.abs(h[0] - h[3]) + Math.abs(h[1] - h[2]);
        float shade = level.getShade(Direction.UP, true) * (1f - 0.12f * Math.min(1f, slope));
        int light = LevelRenderer.getLightColor(level, n.setWithOffset(pos, Direction.UP));
        float[][] quad = {{0, 0, h[0]}, {0, 1, h[2]}, {1, 1, h[3]}, {1, 0, h[1]}};
        for (float[] c : quad) {
            vertex(out, m, c[0], c[2], c[1], tint, shade,
                    top.getU(u0 + c[0] * scale), top.getV(v0 + c[1] * scale), light, 0, 1, 0);
        }

        // Sides. Grass keeps its green top texture down the sides ("connected grass").
        for (Direction d : Direction.Plane.HORIZONTAL) {
            n.setWithOffset(pos, d);
            if (level.getBlockState(n).canOcclude()) continue;
            float[][] v = switch (d) {
                case NORTH -> new float[][]{{1, h[1], 0}, {1, 0, 0}, {0, 0, 0}, {0, h[0], 0}};
                case SOUTH -> new float[][]{{0, h[2], 1}, {0, 0, 1}, {1, 0, 1}, {1, h[3], 1}};
                case WEST -> new float[][]{{0, h[0], 0}, {0, 0, 0}, {0, 0, 1}, {0, h[2], 1}};
                default -> new float[][]{{1, h[3], 1}, {1, 0, 1}, {1, 0, 0}, {1, h[1], 0}};
            };
            TextureAtlasSprite side = top;
            int sideTint = tint;
            if (!grass) {
                List<BakedQuad> q = model.getQuads(state, d, random, data, null);
                if (!q.isEmpty()) side = q.get(0).getSprite();
            }
            int sideLight = LevelRenderer.getLightColor(level, n);
            float sideShade = level.getShade(d, true);
            for (float[] p : v) {
                float along = d.getAxis() == Direction.Axis.Z ? p[0] : p[2];
                float down = Math.max(0f, Math.min(1f, 1f - p[1]));
                vertex(out, m, p[0], p[1], p[2], sideTint, sideShade,
                        side.getU(along * 16f), side.getV(down * 16f), sideLight,
                        d.getStepX(), 0, d.getStepZ());
            }
        }

        if (!level.getBlockState(n.setWithOffset(pos, Direction.DOWN)).canOcclude()) {
            int l = LevelRenderer.getLightColor(level, n);
            float s = level.getShade(Direction.DOWN, true);
            float[][] v = {{0, 1}, {0, 0}, {1, 0}, {1, 1}};
            for (float[] p : v) {
                vertex(out, m, p[0], 0, p[1], tint, s, top.getU(p[0] * 16f), top.getV(p[1] * 16f), l, 0, -1, 0);
            }
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, int rgb, float shade,
                               float u, float v, int light, float nx, float ny, float nz) {
        out.vertex(m, x, y, z)
                .color((rgb >> 16 & 255) / 255f * shade, (rgb >> 8 & 255) / 255f * shade, (rgb & 255) / 255f * shade, 1f)
                .uv(u, v).uv2(light).normal(nx, ny, nz).endVertex();
    }

    /** How far a plant standing on this column must move to sit on the slope. */
    public static float plantOffset(BlockAndTintGetter level, BlockPos pos) {
        Shape.Cells cells = Terrain.cells(level);
        int x = pos.getX(), y = pos.getY() - 1, z = pos.getZ();
        if (!Shape.isSurface(cells, x, y, z)) return 0f;
        return Shape.heightAt(Shape.corners(cells, x, y, z), 0.5f, 0.5f) - 1f;
    }

    private TerrainRenderer() {}
}
