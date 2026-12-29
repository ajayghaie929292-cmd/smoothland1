package dev.glide;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/** Remembers NoCubes collision shapes while the blocks around them stay the same. */
public final class ShapeCache {
    private static final int LIMIT = 4096;
    /** Entries also expire, so NoCubes setting changes take effect. */
    private static final long LIFETIME = 1_000_000_000L;

    public record Key(long pos, boolean player) {}

    private record Entry(Object mesher, BlockState state, BlockState[] around, long made, VoxelShape shape) {}

    private static final ThreadLocal<Map<Key, Entry>> CACHE = ThreadLocal.withInitial(() ->
            new LinkedHashMap<Key, Entry>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Key, Entry> eldest) {
                    return size() > LIMIT;
                }
            });

    private static final Field MESHER;
    private static final Method NEGATIVE, POSITIVE;

    static {
        try {
            ClassLoader loader = ShapeCache.class.getClassLoader();
            MESHER = Class.forName("io.github.cadiboo.nocubes.config.NoCubesConfig$Server", false, loader).getField("mesher");
            Class<?> type = Class.forName("io.github.cadiboo.nocubes.mesh.Mesher", false, loader);
            NEGATIVE = type.getMethod("getNegativeAreaExtension");
            POSITIVE = type.getMethod("getPositiveAreaExtension");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unsupported NoCubes version", e);
        }
    }

    public static VoxelShape get(Key key, BlockState state, BlockGetter level, BlockPos pos) {
        Entry e = CACHE.get().get(key);
        if (e == null || e.state != state || System.nanoTime() - e.made > LIFETIME || e.mesher != mesher()) return null;
        Object mesher = e.mesher;
        Vec3i lo = extension(NEGATIVE, mesher), hi = extension(POSITIVE, mesher);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int i = 0;
        for (int x = -lo.getX(); x <= hi.getX(); x++)
            for (int y = -lo.getY(); y <= hi.getY(); y++)
                for (int z = -lo.getZ(); z <= hi.getZ(); z++)
                    if (level.getBlockState(p.setWithOffset(pos, x, y, z)) != e.around[i++]) return null;
        return e.shape;
    }

    public static void put(Key key, BlockState state, BlockGetter level, BlockPos pos, VoxelShape shape) {
        Object mesher = mesher();
        Vec3i lo = extension(NEGATIVE, mesher), hi = extension(POSITIVE, mesher);
        BlockState[] around = new BlockState[(lo.getX() + hi.getX() + 1) * (lo.getY() + hi.getY() + 1) * (lo.getZ() + hi.getZ() + 1)];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int i = 0;
        for (int x = -lo.getX(); x <= hi.getX(); x++)
            for (int y = -lo.getY(); y <= hi.getY(); y++)
                for (int z = -lo.getZ(); z <= hi.getZ(); z++)
                    around[i++] = level.getBlockState(p.setWithOffset(pos, x, y, z));
        CACHE.get().put(key, new Entry(mesher, state, around, System.nanoTime(), shape));
    }

    private static Object mesher() {
        try {
            return MESHER.get(null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Vec3i extension(Method method, Object mesher) {
        try {
            return (Vec3i) method.invoke(mesher);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private ShapeCache() {}
}
