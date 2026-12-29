package dev.smoothland;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Connects Shape to real blocks. Only natural terrain is smoothed; everything else stays vanilla. */
public final class Terrain {
    public static boolean isNatural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SANDSTONE)
                || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CLAY);
    }

    public static Shape.Cells cells(BlockGetter level) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        return (x, y, z) -> {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (isNatural(s)) return Shape.NATURAL;
            if (s.getBlock() instanceof BushBlock) return Shape.OPEN;
            return s.canOcclude() || !s.getFluidState().isEmpty() ? Shape.SOLID
                    : s.isAir() ? Shape.OPEN : Shape.SOLID;
        };
    }

    private Terrain() {}
}
