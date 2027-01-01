package dev.stride.client;

import com.mojang.blaze3d.vertex.PoseStack;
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

    static void aim(PoseStack pose, MotionState m) {
        // Miniguns are built to hang from the arm, so they keep the arm's angle.
        if (m.gun.kind != 1 && m.gun.kind != 2) return;
        boolean pistol = m.gun.kind == 2;
        float run = m.sprint * (1 - m.aim) * (1 - Math.min(1, m.recoil * 3));

        // Sprinting carries it low, a long gun across the chest.
        float yaw = Mth.rotLerp(run, m.gunYaw, m.facing - (pistol ? 0 : 40));
        float pitch = Mth.lerp(run, Mth.clamp(m.gunPitch, -85, 85), pistol ? 50 : 28);

        // Offsets in radians: lift the muzzle, turn it left, roll the underside left.
        float lift = (pistol ? 0.3f : 0.07f) * m.recoil, turn = 0.03f * m.side * m.recoil, roll = 0;
        float reload = m.reload, p = m.reloadProgress;
        if (reload > 0) {
            if (m.gun.shells) {
                // Rolled over to show the loading port, dipping as each shell goes in.
                roll -= 0.7f * reload;
                lift += (0.15f + 0.05f * Mth.sin(m.reloadTime * 11)) * reload;
            } else {
                // Tip in, drop the magazine, seat the new one, then roll back to work the action.
                float in = smooth(p * 6) * smooth((1 - p) * 6);
                float jolt = pulse(p, 0.71f) + pulse(p, 0.89f);
                float rack = pulse(p * 0.5f + 0.44f, 0.87f);
                roll -= ((pistol ? 0.55f : 0.65f) * in - 0.9f * rack) * reload;
                lift += ((pistol ? 0.5f : 0.3f) * in + 0.14f * jolt) * reload;
                turn += 0.35f * in * reload;
            }
        }
        roll -= 0.35f * m.bolt;
        // Comes up from the hip as it is drawn.
        lift -= 1.1f * m.draw;

        Quaternionf held = new Quaternionf(world)
                .rotateY((180 - yaw) * Mth.DEG_TO_RAD)
                .rotateX(-pitch * Mth.DEG_TO_RAD)
                .rotateY(turn)
                .rotateX(lift)
                .rotateZ(roll);
        Matrix4f matrix = pose.last().pose();
        matrix.translationRotateScale(matrix.getTranslation(new Vector3f()), held, matrix.getScale(new Vector3f()));
        pose.last().normal().set(held);
    }

    private static float smooth(float v) {
        v = Mth.clamp(v, 0, 1);
        return v * v * (3 - 2 * v);
    }

    private static float pulse(float at, float middle) {
        return smooth(1 - Math.abs(at - middle) * 14);
    }
}
