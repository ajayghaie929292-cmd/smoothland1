package dev.stride.client;

import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.InteractionHand;
import dev.stride.Reloads;
import dev.stride.Poser;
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

/** What is remembered between frames for one player. */
final class MotionState {
    private static final Map<AbstractClientPlayer, MotionState> PLAYERS = new WeakHashMap<>();

    float sprint, crouch, air, flying, land, rise, direction = 1;
    /** Ground under each foot, in model pixels above the player's own feet. */
    float groundRight, groundLeft;
    /** Which way the body is drawn facing, and the head's turn away from it, in degrees. */
    float facing, headYaw;
    /** The stroke being drawn. */
    Poser.Swing swingKind = Poser.Swing.USE;
    InteractionHand swingHand = InteractionHand.MAIN_HAND;
    private Item swingItem;
    private long swingStart;
    private float rawAttack;
    private boolean spearUp;
    /** Hanging from a ledge, climbing over it, and hands moving along it. */
    float hang, climb, shimmy;
    /** Where a held gun points: the view, trailing it very slightly. */
    float gunYaw, gunPitch;
    /** Body weight: tipping back (+) or forward (-), banking into a turn, and a landing roll from 0 to 1. */
    float lean, bank, roll;

    private float targetRight, targetLeft, targetDirection = 1;
    private float airTime, fallSpeed, impact, avgSpeed, aimTime, rollTime = -1, sampledYaw = Float.NaN;
    private double sampledX, sampledY, sampledZ;
    private int sampledTick = -1;
    private long time;
    private int swings, swingTick;

    Tacz.Gun gun = new Tacz.Gun();
    float aim, recoil, reload, reloadTime, reloadProgress, bolt, draw, stab, side = 1;
    float boltTime;
    Reloads.Style style = Reloads.Style.AR;
    private float kick;
    private long lastShot, lastMelee, lastFired;

    private void readGun(AbstractClientPlayer player, float dt, boolean snap) {
        gun = Tacz.read(player);
        aim = ease(aim, gun.aim, 20, dt, snap);
        // A new shot time from TaCZ, or failing that the cooldown jumping up.
        boolean shot = !snap && (gun.fired != 0 && gun.fired != lastFired || gun.shot > lastShot + 10);
        lastFired = gun.fired != 0 ? gun.fired : lastFired;
        lastShot = gun.shot;
        if (shot) {
            kick = Math.min(1.25f, kick * 0.5f + 1);
            side = -side;
            if (FirstPersonBody.drawing(player)) Tacz.flashFirstPerson(player);
        }
        kick *= (float) Math.exp(-11 * dt);
        // Fast out, softer back.
        recoil = ease(recoil, kick, kick > recoil ? 55 : 18, dt, snap);
        if (gun.melee > lastMelee + 10) stab = 0.01f;
        lastMelee = gun.melee;
        stab = ease(stab, gun.melee > 250 ? 1 : 0, 18, dt, snap);
        reload = ease(reload, gun.reloading ? 1 : 0, 10, dt, snap);
        if (gun.reloading) {
            reloadTime += dt;
            float total = reloadTime + gun.reloadLeft / 1000f;
            reloadProgress = gun.reloadLeft > 0 ? reloadTime / total : Math.min(1, reloadTime / 2.2f);
        } else if (reload < 0.02f) {
            reloadTime = reloadProgress = 0;
        }
        bolt = ease(bolt, gun.bolting ? 1 : 0, 14, dt, snap);
        boltTime = gun.bolting ? boltTime + dt : bolt < 0.02f ? 0 : boltTime;
        style = Reloads.style(gun.id, gun.type);
        draw = ease(draw, gun.draw > 100 ? 1 : 0, 12, dt, snap);
    }

    static MotionState get(AbstractClientPlayer player) {
        return PLAYERS.computeIfAbsent(player, p -> new MotionState());
    }

    /** How this item swings. Sword swings alternate between forehand and backhand. */
    private static Poser.Swing kind(ItemStack stack, int swings) {
        Item item = stack.getItem();
        if (stack.isEmpty()) return Poser.Swing.PUNCH;
        if (item instanceof AxeItem) return Poser.Swing.CHOP;
        if (item instanceof PickaxeItem) return Poser.Swing.PICK;
        if (item instanceof HoeItem) return Poser.Swing.TILL;
        if (item instanceof ShovelItem) return Poser.Swing.DIG;
        if (item instanceof TridentItem) return Poser.Swing.THRUST;
        if (!(item instanceof SwordItem)) return Poser.Swing.USE;
        return swings % 2 == 0 ? Poser.Swing.SLASH : Poser.Swing.BACKHAND;
    }

    private static float seconds(Poser.Swing swing) {
        return switch (swing) {
            case PUNCH -> 0.4f;
            case CHOP -> 0.75f;
            case TILL -> 0.7f;
            case DIG, SLASH, BACKHAND, THRUST -> 0.6f;
            case THROW -> 0.5f;
            default -> 0.6f;
        };
    }

    /**
     * The swing as drawn: vanilla's is over in 0.3 seconds, so tools and weapons run on their own slower
     * clock. A new click or mining tick waits for the current stroke to finish. Returns 0 to 1.
     */
    static float attack(AbstractClientPlayer player, float partial) {
        MotionState s = get(player);
        long now = System.nanoTime();
        float raw = player.getAttackAnim(partial);
        boolean began = raw > 0 && (s.rawAttack == 0 || raw < s.rawAttack - 0.3f);
        s.rawAttack = raw;
        boolean holding = player.isUsingItem() && player.getUseItem().getUseAnimation() == UseAnim.SPEAR;
        boolean thrown = s.spearUp && !holding && player.getTicksUsingItem() == 0;
        s.spearUp = holding && player.getTicksUsingItem() >= 10;
        InteractionHand hand = player.swingingArm == InteractionHand.OFF_HAND
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (thrown) {
            s.swingKind = Poser.Swing.THROW;
            s.swingHand = InteractionHand.MAIN_HAND;
            s.swingStart = now;
        } else if (began && (s.swingStart == 0 || s.swingKind == Poser.Swing.USE
                || player.getItemInHand(hand).getItem() != s.swingItem
                || (now - s.swingStart) / 1.0e9f > seconds(s.swingKind) * 0.92f)) {
            if (now - s.swingStart > 1_500_000_000L) s.swings = 0;
            else s.swings++;
            ItemStack stack = player.getItemInHand(hand);
            s.swingKind = kind(stack, s.swings);
            s.swingHand = hand;
            s.swingItem = stack.getItem();
            s.swingStart = now;
        }
        if (s.swingKind == Poser.Swing.USE) return raw;
        if (s.swingStart == 0) return 0;
        float t = (now - s.swingStart) / 1.0e9f / seconds(s.swingKind);
        // Done, or the item was put away half way through.
        if (t >= 1 || s.swingKind != Poser.Swing.THROW && player.getItemInHand(s.swingHand).getItem() != s.swingItem) {
            return 0;
        }
        return Math.max(0.001f, t);
    }

    static MotionState update(AbstractClientPlayer player, float partial) {
        MotionState s = get(player);
        long now = System.nanoTime();
        float dt = (now - s.time) / 1.0e9f;
        // First sight, or back after being off screen: jump straight to the current pose.
        boolean snap = s.time == 0 || dt > 0.5f;
        s.time = now;
        dt = Math.min(dt, 0.1f);

        float dx = (float) (player.getX() - player.xo), dz = (float) (player.getZ() - player.zo);
        float speed = Mth.sqrt(dx * dx + dz * dz);
        if (speed > 1.5f) speed = dx = dz = 0; // teleported
        s.readGun(player, dt, snap);
        s.turnBody(player, partial, dx, dz, speed, dt, snap);
        boolean hanging = player instanceof LocalPlayer && LedgeGrab.hanging;
        s.hang = ease(s.hang, hanging ? 1 : 0, 14, dt, snap);
        if (hanging) {
            s.climb = LedgeGrab.climb * (LedgeGrab.climbing ? 1 : 0);
            s.shimmy = LedgeGrab.travelled * 9;
            s.facing = LedgeGrab.yaw;
            float look = Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot) - s.facing);
            s.headYaw = Mth.clamp(look, -75f, 75f);
        }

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
            if (s.airTime > 0.25f && s.fallSpeed > 0.25f) {
                // A hard landing at a run turns into a roll; otherwise the knees take it.
                if (s.fallSpeed > 0.68f && speed > 0.1f) s.rollTime = 0;
                else s.impact = Math.min(1f, (s.fallSpeed - 0.2f) * 1.8f);
            }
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

        if (s.rollTime >= 0) {
            s.rollTime += dt;
            s.roll = s.rollTime / 0.6f;
            if (snap || s.roll >= 1) {
                s.rollTime = -1;
                s.roll = 0;
            }
        }
        return s;
    }

    private static float ease(float value, float target, float rate, float dt, boolean snap) {
        return snap ? target : value + (target - value) * (1 - (float) Math.exp(-rate * dt));
    }

    private void turnBody(AbstractClientPlayer player, float partial, float dx, float dz, float speed, float dt,
                          boolean snap) {
        float look = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
        boolean shooting = gun.kind > 0 && (gun.aim > 0.05f || recoil > 0.05f || gun.reloading || gun.melee > 0);
        aimTime = player.swinging || player.isUsingItem() || shooting || gun.kind > 0 && !player.isSprinting() ? 0.6f : Math.max(0, aimTime - dt);
        float follow = snap ? 1 : 1 - (float) Math.exp(-28 * dt);
        gunYaw = Mth.wrapDegrees(gunYaw + Mth.wrapDegrees(look - gunYaw) * follow);
        gunPitch += (player.getViewXRot(partial) - gunPitch) * follow;
        // Face where you're going; face where you look when acting, or when the view swings far round.
        float target = facing;
        if (aimTime > 0) target = look;
        else if (speed > 0.04f) target = (float) Math.toDegrees(Math.atan2(-dx, dz));
        else if (Math.abs(Mth.wrapDegrees(look - facing)) > 80) target = look;

        float turn = 0;
        if (snap) {
            facing = Mth.wrapDegrees(look);
        } else {
            turn = Mth.wrapDegrees(target - facing) * (1 - (float) Math.exp(-12 * dt));
            turn = Mth.clamp(turn, -720 * dt, 720 * dt);
            facing = Mth.wrapDegrees(facing + turn);
        }
        float away = Mth.wrapDegrees(look - facing);
        headYaw = Mth.clamp(away, -75f, 75f) * Mth.clamp((160 - Math.abs(away)) / 50, 0f, 1f);

        float yaw = facing * Mth.DEG_TO_RAD;
        float forward = -Mth.sin(yaw) * dx + Mth.cos(yaw) * dz;
        if (forward > 0.02f) targetDirection = 1;
        else if (forward < -0.02f) targetDirection = -1;

        // Lean is how far the speed is running ahead of, or behind, its recent average.
        avgSpeed = ease(avgSpeed, speed, 6, dt, snap);
        lean = ease(lean, Mth.clamp((avgSpeed - speed) * 3, -0.22f, 0.22f), 10, dt, snap);
        float banking = dt > 0 ? turn / dt * speed * 0.0035f : 0;
        bank = ease(bank, -Mth.clamp(banking, -0.2f, 0.2f), 8, dt, snap);
    }

    private void sample(AbstractClientPlayer player) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (!player.onGround() || player.distanceToSqr(camera) > 32 * 32) {
            targetRight = targetLeft = 0;
            sampledYaw = Float.NaN;
            return;
        }
        // Ray casts aren't free: repeat only after moving or turning, or twice a second.
        if (player.tickCount % 10 != 0 && Math.abs(Mth.wrapDegrees(facing - sampledYaw)) < 5
                && player.distanceToSqr(sampledX, sampledY, sampledZ) < 0.0025) return;
        sampledX = player.getX();
        sampledY = player.getY();
        sampledZ = player.getZ();
        sampledYaw = facing;
        // Towards the player's right-hand side.
        float yaw = facing * Mth.DEG_TO_RAD;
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
