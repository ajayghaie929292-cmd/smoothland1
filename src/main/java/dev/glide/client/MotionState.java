package dev.glide.client;

import dev.glide.Poser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** What is remembered between frames for one player: blend weights and the ground under the feet. */
final class MotionState {
    private static final Map<AbstractClientPlayer, MotionState> PLAYERS = new WeakHashMap<>();

    float sprint, crouch, air, flying, land, rise, direction = 1;
    /** Ground under each foot, in model pixels above the player's own feet. */
    float groundRight, groundLeft;

    private float targetRight, targetLeft, targetDirection = 1;
    private float airTime, fallSpeed, impact, sampledYaw = Float.NaN;
    private double sampledX, sampledY, sampledZ;
    private int sampledTick = -1;
    private long time;
    private float lastProgress;
    private int swings, swingTick;

    /** How this item swings. Sword swings alternate between forehand and backhand. */
    static Poser.Swing swing(AbstractClientPlayer player, ItemStack stack, float progress) {
        Item item = stack.getItem();
        if (stack.isEmpty()) return Poser.Swing.PUNCH;
        if (item instanceof AxeItem) return Poser.Swing.CHOP;
        if (item instanceof PickaxeItem || item instanceof HoeItem) return Poser.Swing.PICK;
        if (item instanceof ShovelItem) return Poser.Swing.DIG;
        if (!(item instanceof SwordItem)) return Poser.Swing.USE;
        MotionState s = PLAYERS.computeIfAbsent(player, p -> new MotionState());
        // Progress falling back means a new swing began; after a pause the combo starts over.
        if (player.tickCount - s.swingTick > 30) s.swings = 0;
        else if (progress + 0.3f < s.lastProgress) s.swings++;
        s.lastProgress = progress;
        s.swingTick = player.tickCount;
        return s.swings % 2 == 0 ? Poser.Swing.SLASH : Poser.Swing.BACKHAND;
    }

    static MotionState update(AbstractClientPlayer player) {
        MotionState s = PLAYERS.computeIfAbsent(player, p -> new MotionState());
        long now = System.nanoTime();
        float dt = (now - s.time) / 1.0e9f;
        // First sight, or back after being off screen: jump straight to the current pose.
        boolean snap = s.time == 0 || dt > 0.5f;
        s.time = now;
        dt = Math.min(dt, 0.1f);

        if (s.sampledTick != player.tickCount) {
            s.sampledTick = player.tickCount;
            s.sample(player);
        }

        float dy = (float) (player.getY() - player.yo);
        boolean offGround = !player.onGround() && !player.isInWater() && !player.onClimbable();
        if (offGround) {
            s.airTime += dt;
            s.fallSpeed = Math.max(s.fallSpeed, -dy);
        } else {
            if (s.airTime > 0.25f && s.fallSpeed > 0.25f) s.impact = Math.min(1f, (s.fallSpeed - 0.2f) * 1.8f);
            s.airTime = 0;
            s.fallSpeed = 0;
        }
        // A short drop off a slope or stair is not a jump.
        boolean airborne = offGround && (s.airTime > 0.15f || dy > 0.15f);
        boolean flying = player instanceof LocalPlayer ? player.getAbilities().flying
                : s.airTime > 1.5f && Math.abs(dy) < 0.05f;

        s.sprint = ease(s.sprint, player.isSprinting() ? 1 : 0, 7, dt, snap);
        s.crouch = ease(s.crouch, player.isCrouching() ? 1 : 0, 16, dt, snap);
        s.air = ease(s.air, airborne ? 1 : 0, 12, dt, snap);
        s.flying = ease(s.flying, flying ? 1 : 0, 6, dt, snap);
        s.rise = ease(s.rise, Mth.clamp(dy * 4, -1f, 1f), 10, dt, snap);
        s.impact *= (float) Math.exp(-7 * dt);
        s.land = ease(s.land, s.impact, 25, dt, snap);
        s.direction = ease(s.direction, s.targetDirection, 12, dt, snap);
        s.groundRight = ease(s.groundRight, s.targetRight, 18, dt, snap);
        s.groundLeft = ease(s.groundLeft, s.targetLeft, 18, dt, snap);
        return s;
    }

    private static float ease(float value, float target, float rate, float dt, boolean snap) {
        return snap ? target : value + (target - value) * (1 - (float) Math.exp(-rate * dt));
    }

    private void sample(AbstractClientPlayer player) {
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double forward = -Mth.sin(yaw) * (player.getX() - player.xo) + Mth.cos(yaw) * (player.getZ() - player.zo);
        if (forward > 0.02) targetDirection = 1;
        else if (forward < -0.02) targetDirection = -1;

        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (!player.onGround() || player.distanceToSqr(camera) > 32 * 32) {
            targetRight = targetLeft = 0;
            sampledYaw = Float.NaN;
            return;
        }
        // Ray casts are costly with NoCubes: repeat only after moving or turning, or twice a second.
        if (player.tickCount % 10 != 0 && Math.abs(Mth.wrapDegrees(player.yBodyRot - sampledYaw)) < 5
                && player.distanceToSqr(sampledX, sampledY, sampledZ) < 0.0025) return;
        sampledX = player.getX();
        sampledY = player.getY();
        sampledZ = player.getZ();
        sampledYaw = player.yBodyRot;
        // Towards the player's right-hand side.
        double rx = -Mth.cos(yaw) * 0.12, rz = -Mth.sin(yaw) * 0.12;
        targetRight = ground(player, sampledX + rx, sampledZ + rz);
        targetLeft = ground(player, sampledX - rx, sampledZ - rz);
    }

    private static float ground(AbstractClientPlayer player, double x, double z) {
        double y = player.getY();
        BlockHitResult hit = player.level().clip(new ClipContext(new Vec3(x, y + 0.6, z), new Vec3(x, y - 0.6, z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS || hit.isInside()) return 0;
        double height = hit.getLocation().y - y;
        if (height < -0.55 || height > 0.5) return 0;
        return (float) (Mth.clamp(height, -0.4, 0.4) * 16 / 0.9375);
    }
}
