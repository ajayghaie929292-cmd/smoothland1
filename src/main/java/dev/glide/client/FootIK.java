package dev.glide.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** Measures how far the ground under each foot is below or above the player's own feet. */
final class FootIK {
    private static final Map<AbstractClientPlayer, FootIK> STATES = new WeakHashMap<>();

    /** Smoothed ground height under each foot, in blocks. */
    float right, left;
    private float targetRight, targetLeft;
    private int sampledTick = -1;
    private long time;

    static FootIK update(AbstractClientPlayer player, float partial, float rightSwing, float leftSwing) {
        FootIK s = STATES.computeIfAbsent(player, p -> new FootIK());
        // Ray casts are costly with NoCubes, so only measure once per game tick.
        if (s.sampledTick != player.tickCount) {
            s.sampledTick = player.tickCount;
            s.targetRight = player.onGround() ? ground(player, 0.12, rightSwing) : 0f;
            s.targetLeft = player.onGround() ? ground(player, -0.12, leftSwing) : 0f;
        }
        long now = System.nanoTime();
        float blend = 1f - (float) Math.exp(-Math.min(0.1, (now - s.time) / 1.0e9) * 18);
        s.time = now;
        s.right += (s.targetRight - s.right) * blend;
        s.left += (s.targetLeft - s.left) * blend;
        return s;
    }

    private static float ground(AbstractClientPlayer player, double side, float swing) {
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double forward = Mth.sin(swing) * 0.7;
        double x = player.getX() - Mth.cos(yaw) * side - Mth.sin(yaw) * forward;
        double z = player.getZ() - Mth.sin(yaw) * side + Mth.cos(yaw) * forward;
        Vec3 from = new Vec3(x, player.getY() + 0.6, z);
        HitResult hit = player.level().clip(new ClipContext(from, from.add(0, -1.2, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) return 0f;
        return Mth.clamp((float) (hit.getLocation().y - player.getY()), -0.4f, 0.4f);
    }
}
