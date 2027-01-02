package dev.stride.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.stride.Reloads;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Points a TaCZ gun where the player looks, held level, whatever angle the arm is at. The arm only decides
 * where the grip is; the gun's tilt, reload turns and kick are all set here.
 */
final class GunHold {
    /** Turns world directions into the pose stack's, captured before the player model moves it. */
    private static final Quaternionf world = new Quaternionf();

    static void capture(PoseStack pose) {
        pose.last().pose().getNormalizedRotation(world);
    }

    /** Where an aimed gun's grip sits in front of your eyes. */
    static Vector3f onScreen(boolean pistol) {
        return new Vector3f(0, -0.22f, pistol ? -0.65f : -0.6f);
    }

    static void aim(PoseStack pose, MotionState m, boolean own) {
        // Miniguns are built to hang from the arm, so they keep the arm's angle.
        if (m.gun.kind != 1 && m.gun.kind != 2) return;
        boolean pistol = m.gun.kind == 2;
        float run = m.sprint * (1 - m.aim) * (1 - Math.min(1, m.recoil * 3));

        // Sprinting carries it low, a long gun across the chest.
        float yaw = Mth.rotLerp(run, m.gunYaw, m.facing - (pistol ? 0 : 40));
        float pitch = Mth.lerp(run, Mth.clamp(m.gunPitch, -85, 85), pistol ? 50 : 28);

        // Offsets in radians: lift the muzzle, turn it left, roll the underside left.
        float lift = (pistol ? 0.3f : 0.07f) * m.recoil, turn = 0.03f * m.side * m.recoil, roll = 0;
        if (m.reload > 0) {
            float[] tip = Reloads.gun(m.style, m.reloadProgress, m.reloadTime);
            lift += tip[0] * m.reload;
            turn += tip[1] * m.reload;
            roll += tip[2] * m.reload;
        }
        // Between shots the gun cants to meet the working hand.
        roll += 0.3f * m.bolt;
        // Comes up from the hip as it is drawn.
        lift -= 1.1f * m.draw;

        Quaternionf held = new Quaternionf(world)
                .rotateY((180 - yaw) * Mth.DEG_TO_RAD)
                .rotateX(-pitch * Mth.DEG_TO_RAD)
                .rotateY(turn)
                .rotateX(lift)
                .rotateZ(roll);
        Matrix4f matrix = pose.last().pose();
        Vector3f at = matrix.getTranslation(new Vector3f());
        // Seen from your own eyes, aiming brings it into the middle of the screen, sights just under centre.
        if (own) at.lerp(onScreen(pistol), m.aim * (1 - m.reload));
        // One even size, whatever the slimmed forearm holding it has been scaled to.
        Vector3f size = matrix.getScale(new Vector3f());
        matrix.translationRotateScale(at, held, Math.max(size.x, Math.max(size.y, size.z)));
        pose.last().normal().set(held);
        // Where the right hand has left the grip to work a bolt, leave the gun behind.
        float[] away = Reloads.rightHand(m.style, m.reload, m.reloadProgress, m.bolt, m.boltTime);
        matrix.translate(-away[0] / 16, -away[1] / 16, -away[2] / 16);
    }
}
