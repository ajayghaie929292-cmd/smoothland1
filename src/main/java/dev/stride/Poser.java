package dev.stride;

/**
 * Turns a player's state into bone angles. Pure math, no Minecraft classes.
 * GeckoLib directions: +x swings a hanging limb forward, +y turns left, +z moves a right-side limb outward.
 */
public final class Poser {
    public static final int ROOT = 0, BODY = 1, HEAD = 2, RIGHT_ARM = 3, RIGHT_FOREARM = 4,
            LEFT_ARM = 5, LEFT_FOREARM = 6, RIGHT_LEG = 7, RIGHT_SHIN = 8, LEFT_LEG = 9, LEFT_SHIN = 10;
    public static final String[] BONES = {"root", "body", "head", "right_arm", "right_forearm", "left_arm",
            "left_forearm", "right_leg", "right_shin", "left_leg", "left_shin"};

    public enum Hold { EMPTY, ITEM, BLOCK, BOW, CROSSBOW_CHARGE, CROSSBOW_HOLD, SPEAR, SPYGLASS, HORN, BRUSH, EAT }

    public enum Swing { USE, PUNCH, SLASH, BACKHAND, CHOP, PICK, DIG, TILL, THRUST, THROW }

    public static final class State {
        public float phase, amount, age;
        /** Blend weights, 0 to 1. */
        public float sprint, crouch, air, flying, land;
        /** +1 rising fast, -1 falling fast. */
        public float rise;
        /** +1 walking forwards, -1 backwards. */
        public float direction = 1;
        /** Ground under each foot, in model pixels above the player's own feet. */
        public float groundRight, groundLeft;
        public float headPitch, headYaw;
        public float attack, charge;
        public boolean attackRight = true;
        public Hold right = Hold.EMPTY, left = Hold.EMPTY;
        public Swing swing = Swing.USE;
        /** Body weight: tipping back (+) or forward (-), and banking into a turn, in radians. */
        public float lean, bank;
        /** Progress through a landing roll, 0 to 1. */
        public float roll;
        /** A gun in the right hand: 0 none, 1 long gun, 2 pistol, 3 minigun. */
        public int gun;
        /** Gun blends, 0 to 1; reloadTime is seconds into a reload. */
        public float aim, recoil, reload, reloadTime, reloadProgress, bolt, draw, stab, side;
        public boolean shells;
        /** Hanging from a ledge (0 to 1), climbing over it (0 to 1), and hand-over-hand phase. */
        public float hang, climb, shimmy;
        public Reloads.Style style = Reloads.Style.AR;
        /** Seconds since the action started being worked. */
        public float boltTime;
        /** Where your own first-person view wants the grip, in model pixels, and how strongly. */
        public float[] viewGrip;
        public float viewAim;
        /** A pistol held and fired with the right hand only. */
        public boolean oneHand;
    }

    private static final float PI = (float) Math.PI;

    /** Result per bone: {rotX, rotY, rotZ, posX, posY, posZ}. */
    public static float[][] pose(State s) {
        float a = s.amount, sin = sin(s.phase), cos = cos(s.phase);
        float run = s.sprint * (1 - s.crouch);
        float ground = 1 - s.air;
        float up = Math.max(0, s.rise), down = Math.max(0, -s.rise);
        float jump = s.air * (1 - s.flying), hover = s.air * s.flying;
        float jog = clamp((a - 0.45f) / 0.35f, 0, 1) * (1 - s.crouch), bent = Math.max(jog, run);
        // How tightly a landing roll has the body curled.
        float tuck = s.roll > 0 ? Math.min(1, 1.6f * sin(PI * s.roll)) : 0;

        // Legs swing about as far as vanilla's. The knee runs a little ahead of the hip,
        // so it is already bent when the foot leaves the ground and straight when it lands.
        float stride = lerp(run, 0.88f, 1.05f) * (1 - 0.45f * s.crouch) * a;
        float kneeSwing = lerp(run, 1.0f, 1.45f) * (1 - 0.5f * s.crouch) * a;
        float step = sin * s.direction, lead = sin(s.phase + 0.25f) * s.direction;
        float rightThigh = -cos * stride, leftThigh = cos * stride;
        float rightKnee = pos(lead) * kneeSwing + 0.3f * pos(-step) * pos(-cos) * a + 0.1f * run * a;
        float leftKnee = pos(-lead) * kneeSwing + 0.3f * pos(step) * pos(cos) * a + 0.1f * run * a;

        float squat = 0.16f * s.crouch + 0.55f * s.land;
        float kneel = 0.34f * s.crouch + 1.1f * s.land;
        rightThigh += squat;
        leftThigh += squat;
        rightKnee += kneel;
        leftKnee += kneel;

        // A jump draws one knee up and trails the other leg; falling reaches for the ground.
        rightThigh = lerp(jump, rightThigh, 0.45f + 0.45f * up - 0.1f * down);
        leftThigh = lerp(jump, leftThigh, -0.12f - 0.08f * up - 0.08f * down);
        rightKnee = lerp(jump, rightKnee, 0.8f + 0.6f * up - 0.35f * down);
        leftKnee = lerp(jump, leftKnee, 0.45f + 0.2f * up + 0.15f * down);
        rightThigh = lerp(hover, rightThigh, 0.12f);
        leftThigh = lerp(hover, leftThigh, -0.05f);
        rightKnee = lerp(hover, rightKnee, 0.25f);
        leftKnee = lerp(hover, leftKnee, 0.4f);

        // Braking hard puts one foot out in front to catch the weight.
        float brake = clamp((s.lean - 0.04f) / 0.14f, 0, 1) * ground * (1 - s.crouch);
        rightThigh = lerp(tuck, lerp(brake, rightThigh, 0.55f), 1.5f);
        rightKnee = lerp(tuck, lerp(brake, rightKnee, 0.15f), 2.2f);
        leftThigh = lerp(tuck, lerp(brake, leftThigh, -0.2f), 1.7f);
        leftKnee = lerp(tuck, lerp(brake, leftKnee, 0.7f), 2.0f);

        // Hips sink far enough to keep the lower foot on the ground.
        float plant = Math.max(Math.max(s.crouch, Math.max(s.land, brake)), lerp(run, 0.65f, 0.4f));
        float lift = -Math.min(footHeight(rightThigh, rightKnee), footHeight(leftThigh, leftKnee)) * plant * ground * (1 - tuck);

        // Each foot reaches for its own ground height (mostly while slow or standing).
        float reach = ground * (1 - 0.65f * a) * (1 - tuck);
        float groundRight = s.groundRight * reach, groundLeft = s.groundLeft * reach;
        float drop = clamp(Math.min(groundRight, groundLeft), -5, 0);
        float rightFold = fold(rightThigh, rightKnee, Math.min(5, groundRight - drop));
        float leftFold = fold(leftThigh, leftKnee, Math.min(5, groundLeft - drop));
        rightThigh += rightFold;
        rightKnee += 2 * rightFold;
        leftThigh += leftFold;
        leftKnee += 2 * leftFold;
        lift += drop;

        // Torso.
        float bodyX = -(0.04f * a + 0.06f * jog * a + 0.3f * run * a + 0.5f * s.crouch + 0.2f * s.land + jump * (0.05f + 0.07f * up));
        float bodyY = cos * 0.09f * a * (1 - 0.5f * s.crouch) * ground;

        // Arms: {pitch, yaw, roll, elbow}, relative to the torso.
        float swing = lerp(run, 0.85f, 1.05f) * (1 - 0.4f * s.crouch) * a;
        float breatheRoll = cos(s.age * 0.09f) * 0.04f + 0.05f, breathePitch = sin(s.age * 0.067f) * 0.04f;
        float rightPitch = cos * swing + breathePitch, leftPitch = -cos * swing - breathePitch;
        float rightElbow = lerp(bent, 0.1f + 0.45f * pos(rightPitch), lerp(run, 0.75f, 1.0f) + 0.18f * rightPitch);
        float leftElbow = lerp(bent, 0.1f + 0.45f * pos(leftPitch), lerp(run, 0.75f, 1.0f) + 0.18f * leftPitch);
        float elbowAir = 0.45f + 0.3f * up - 0.15f * down;
        float out = breatheRoll + 0.06f * run + jump * (0.25f + 0.15f * up + 0.7f * down) + 0.12f * hover + 0.35f * s.land;
        float[] right = {lerp(jump, rightPitch, 0.05f + 0.6f * up + 0.2f * down) + 0.1f * s.crouch + 0.3f * s.land,
                0, out, lerp(jump, rightElbow, elbowAir) + 0.5f * s.land};
        float[] left = {lerp(jump, leftPitch, 0.4f + 0.7f * up + 0.15f * down) + 0.1f * s.crouch + 0.3f * s.land,
                0, -out, lerp(jump, leftElbow, elbowAir) + 0.5f * s.land};

        hold(s, s.right, right, 1, bodyX, bodyY);
        hold(s, s.left, left, -1, bodyX, bodyY);
        twoHanded(s, right, left, bodyX, bodyY);

        // Trident drawn back over the shoulder, the other hand sighting along the throw.
        if (s.right == Hold.SPEAR || s.left == Hold.SPEAR) {
            boolean main = s.right == Hold.SPEAR;
            int side = main ? 1 : -1;
            float c = s.charge, twist = -0.5f * side * c;
            bodyY += twist;
            bodyX += 0.14f * c;
            blend(main ? right : left, c, 2.75f - bodyX, -0.2f * side - twist, 0.4f * side, 0.55f);
            blend(main ? left : right, c, 1.45f + s.headPitch - bodyX, 0.25f * side - twist, 0, 0.08f);
        }

        if (s.gun > 0) {
            bodyX += 0.07f * s.recoil - 0.08f * s.reload;
            bodyY = gun(s, right, left, bodyX, bodyY, run);
        }

        if (s.attack > 0 && s.gun == 0) {
            float t = s.attack;
            float[] arm = s.attackRight ? right : left;
            int side = s.attackRight ? 1 : -1;
            if (s.swing == Swing.USE) {
                // Placing and other items: the same curve vanilla uses.
                float twist = sin((float) Math.sqrt(t) * PI * 2) * 0.2f * side;
                float eased = 1 - (1 - t) * (1 - t) * (1 - t) * (1 - t);
                float chop = sin(eased * PI) * 1.2f + sin(t * PI) * (s.headPitch * -1 - 0.7f) * -0.75f;
                bodyY -= twist;
                arm[0] += chop;
                arm[1] -= twist * 2;
                arm[2] -= sin(t * PI) * 0.4f;
            } else {
                // Wind up, strike, follow through. Strikes aim where the player looks.
                float[][] keys = keys(s.swing);
                float aim = s.headPitch * 0.6f;
                arm[0] = track(t, keys, 1, arm[0], 1, aim);
                arm[1] = track(t, keys, 2, arm[1], side, 0);
                arm[2] = track(t, keys, 3, arm[2], side, 0);
                arm[3] = track(t, keys, 4, arm[3], 1, 0);
                bodyY += track(t, keys, 5, 0, side, 0);
                bodyX += track(t, keys, 6, 0, 1, 0);
                // A free hand helps with the shovel.
                if (s.swing == Swing.DIG && (s.attackRight ? s.left : s.right) == Hold.EMPTY) {
                    float[] other = s.attackRight ? left : right;
                    other[0] = track(t, keys, 1, other[0], 1, aim - 0.15f);
                    other[1] = track(t, keys, 2, other[1], 0, -0.6f * side);
                    other[2] = track(t, keys, 3, other[2], 0, 0);
                    other[3] = track(t, keys, 4, other[3], 0, 0.75f);
                }
            }
        }

        if (tuck > 0) {
            bodyX = lerp(tuck, bodyX, -0.6f);
            for (float[] arm : new float[][] {right, left}) {
                arm[0] = lerp(tuck, arm[0], 1.0f);
                arm[3] = lerp(tuck, arm[3], 1.6f);
            }
        }
        if (s.hang > 0) {
            float h = s.hang, c = smooth(s.climb), grip = sin(s.shimmy) * 0.22f;
            // Arms overhead, then pushing down past the hips as the body comes over the lip.
            blend(right, h, lerp(c, 2.95f - pos(grip), 0.35f), 0, 0.12f + grip * 0.5f, lerp(c, 0.12f + pos(grip), 0.5f));
            blend(left, h, lerp(c, 2.95f - pos(-grip), 0.35f), 0, -0.12f + grip * 0.5f, lerp(c, 0.12f + pos(-grip), 0.5f));
            float knee = sin(Math.min(1, s.climb * 1.15f) * PI);
            rightThigh = lerp(h, rightThigh, 0.1f + grip * 0.6f + 1.5f * knee);
            leftThigh = lerp(h, leftThigh, 0.05f - grip * 0.6f + 0.3f * knee);
            rightKnee = lerp(h, rightKnee, 0.3f + pos(grip) + 1.7f * knee);
            leftKnee = lerp(h, leftKnee, 0.4f + pos(-grip) + 0.5f * knee);
            bodyX = lerp(h, bodyX, -0.45f * knee);
            bodyY = lerp(h, bodyY, grip * 0.4f);
            lift = lerp(h, lift, 0);
        }
        // A roll turns the curled body about its own middle (17 up, 5 forward), held low to the ground.
        float spin = s.roll > 0 ? -2 * PI * smooth(s.roll) : 0;

        float[][] bones = new float[BONES.length][6];
        bones[ROOT][4] = lift + 17 - 17 * cos(spin) - 5 * sin(spin) - 6 * tuck;
        // Sneaking as in vanilla: hips back and the upper body sunk onto the legs.
        bones[ROOT][5] = 3f * s.crouch - 5 - 17 * sin(spin) + 5 * cos(spin);
        rotate(bones[ROOT], s.lean + spin, 0, s.bank);
        if (s.gun > 0) {
            // Shoulders shoved back by each shot.
            float back = (s.gun == 2 ? 0.5f : 1.3f) * s.recoil;
            bones[RIGHT_ARM][5] = back;
            bones[LEFT_ARM][5] = back * 0.7f;
        }
        bones[BODY][4] = -2.5f * s.crouch;
        rotate(bones[BODY], bodyX, bodyY, 0);
        rotate(bones[HEAD], s.headPitch - bodyX - 0.7f * s.lean - 0.5f * tuck - 0.3f * s.reload, wrap(s.headYaw) - bodyY, -0.7f * s.bank);
        rotate(bones[RIGHT_ARM], right[0], right[1], right[2]);
        rotate(bones[RIGHT_FOREARM], right[3], 0, 0);
        rotate(bones[LEFT_ARM], left[0], left[1], left[2]);
        rotate(bones[LEFT_FOREARM], left[3], 0, 0);
        rotate(bones[RIGHT_LEG], rightThigh, 0, 0);
        rotate(bones[RIGHT_SHIN], -rightKnee, 0, 0);
        rotate(bones[LEFT_LEG], leftThigh, 0, 0);
        rotate(bones[LEFT_SHIN], -leftKnee, 0, 0);
        if (s.gun > 0) {
            float[] away = Reloads.rightHand(s.style, s.reload, s.reloadProgress, s.bolt, s.boltTime);
            bones[3][3] -= away[0];
            bones[3][4] += away[1];
            bones[3][5] += away[2];
        }
        boolean ownAim = s.viewGrip != null && s.viewAim > 0.99f;
        if (s.gun > 0 && s.gun != 3 && !s.oneHand && s.aim > 0 && !ownAim) {
            // Aiming: the gun comes up to the eye, long guns tucked in close, pistols at arm's length.
            float weight = s.aim * (1 - s.reload) * (1 - s.draw) * (1 - s.stab) * (1 - s.hang);
            SupportHand.shoulderGun(bones, wrap(s.headYaw), s.headPitch, s.gun == 2 ? 11 : 9, s.recoil, weight);
        }
        if (s.gun > 0 && s.gun != 3 && !s.oneHand && !ownAim) {
            // Only while it is simply being held or aimed; the other actions move the hand themselves.
            float weight = (1 - s.reload) * (1 - s.draw) * (1 - s.stab) * (1 - s.hang)
                    * (s.style == Reloads.Style.TUBE ? 1 - s.bolt : 1);
            if (weight > 0) {
                float carried = s.sprint * (1 - s.aim) * (1 - Math.min(1, s.recoil * 3));
                boolean pistol = s.gun == 2;
                SupportHand.reach(bones, lerp(carried, wrap(s.headYaw), pistol ? 0 : 0.7f),
                        lerp(carried, s.headPitch, pistol ? -0.87f : -0.49f), pistol ? 0.5f : 7, weight);
            }
        }
        if (s.gun > 0 && s.gun != 3 && s.viewGrip != null && s.viewAim > 0) {
            float turn = wrap(s.headYaw), pitch = s.headPitch;
            float[] grip = {s.viewGrip[0], s.viewGrip[1] - bones[ROOT][4], s.viewGrip[2] - bones[ROOT][5]};
            // The hands sit under the grip so they wrap it without covering the gun.
            float[] main = {grip[0] + cos(turn) * 0.5f, grip[1] - 1.5f, grip[2] - sin(turn) * 0.5f};
            SupportHand.place(bones, true, main, s.viewAim);
            if (!s.oneHand) {
                // Pistols are cupped against the other hand; long guns are held further up.
                float along = s.gun == 2 ? 0 : 5, across = s.gun == 2 ? 1.5f : 0.5f;
                float[] other = {
                        grip[0] - sin(turn) * cos(pitch) * along - cos(turn) * across,
                        grip[1] + sin(pitch) * along - 2.2f,
                        grip[2] - cos(turn) * cos(pitch) * along + sin(turn) * across};
                SupportHand.place(bones, false, other, s.viewAim);
            }
        }
        return bones;
    }

    /** Both arms on a gun. Arms are {pitch, yaw, roll, elbow}; returns the torso twist. */
    private static float gun(State s, float[] right, float[] left, float bodyX, float bodyY, float run) {
        boolean pistol = s.gun == 2, heavy = s.gun == 3;
        float look = s.headPitch, turn = wrap(s.headYaw), bob = sin(s.phase * 2) * 0.08f * s.amount;
        float[] r, l;
        // Recoil pushes through the other poses, so firing always raises the gun.
        float aim = Math.max(s.aim, Math.min(1, s.recoil * 3));
        if (heavy) {
            // TaCZ models miniguns to point forward from a hanging arm: carried at the hip.
            r = new float[] {0.05f + look, 0.1f + turn, 0.12f, 0.1f};
            l = new float[] {0.65f + 0.6f * look, -0.8f + turn, 0, 0.8f};
            r[0] += bob * 0.5f;
            l[0] += bob * 0.5f;
        } else {
            // Low ready.
            r = pistol ? new float[] {0.35f, 0.35f, 0, 0.85f} : new float[] {0.35f, 0.3f, 0.05f, 0.9f};
            l = pistol ? new float[] {0.45f, -0.75f, 0, 0.8f} : new float[] {0.85f, -0.75f, 0, 0.55f};
            // The arms follow the view, so the gun can be pointed anywhere without aiming.
            r[0] += 0.8f * look;
            l[0] += 0.8f * look;
            r[1] += turn;
            l[1] += turn;
            // Running: a long gun goes across the chest, a pistol pumps with the arm.
            if (pistol) {
                blend(r, run, right[0], 0, 0.1f, 1.3f);
                blend(l, run, left[0], left[1], left[2], left[3]);
            } else {
                blend(r, run, 0.2f + bob, 0.55f, 0.1f, 1.35f);
                blend(l, run, 0.75f + bob, -0.7f, 0, 1.0f);
            }
            // Aiming: the forearm comes level with the line of sight.
            if (pistol) {
                blend(r, aim, 1.47f + look, 0.33f + turn, 0, 0.1f);
                blend(l, aim, 1.3f + look, -0.62f + turn, 0, 0.3f);
            } else {
                blend(r, aim, 0.75f + look, 0.25f + turn, 0.1f, 0.82f);
                blend(l, aim, 1.25f + look, -0.75f + turn, 0, 0.35f);
            }
        }
        boolean single = pistol && s.oneHand;
        if (single) {
            // Side-on stance: gun arm out straight, the other arm loose.
            r = new float[] {0.3f + 0.8f * look, 0.1f + turn, 0.08f, 0.45f};
            blend(r, run, right[0], 0, 0.1f, 1.2f);
            blend(r, aim, 1.52f + look, 0.08f + turn, 0, 0.04f);
            l = left.clone();
            blend(l, aim, -0.12f, 0, -0.14f, 0.35f);
        }
        if (s.reload > 0) reload(s, r, l);
        // Working the action between shots: pump and lever here, bolts by moving the hand itself.
        float stroke = pos(sin(Math.min(1, s.boltTime / 0.6f) * PI));
        if (s.style == Reloads.Style.TUBE) {
            l[0] -= 0.35f * stroke * s.bolt;
            l[3] += 0.9f * stroke * s.bolt;
        } else if (s.style == Reloads.Style.LEVER) {
            r[3] += 0.6f * stroke * s.bolt;
            r[0] -= 0.25f * stroke * s.bolt;
        }
        // Butt stroke.
        blend(r, s.stab, 1.5f, 0.45f, 0, 0.1f);
        blend(l, s.stab, 1.35f, -0.5f, 0, 0.3f);
        // Taking it out.
        blend(r, s.draw, 0, 0, 0.1f, 0.4f);
        blend(l, s.draw, 0.2f, -0.2f, 0, 0.3f);
        // The kick: a pistol flips up, a long gun drives into the shoulder, each shot a little to one side.
        float kick = s.recoil, jitter = s.side * kick;
        if (single) {
            // Nothing steadies it, so the whole arm jumps.
            r[0] += 0.4f * kick;
            r[3] += 0.45f * kick;
        } else if (pistol) {
            r[0] += 0.22f * kick;
            l[0] += 0.18f * kick;
            r[3] += 0.4f * kick;
            l[3] += 0.3f * kick;
        } else if (heavy) {
            r[0] += 0.07f * kick;
            l[0] += 0.07f * kick;
        } else {
            r[0] += 0.05f * kick;
            l[0] += 0.09f * kick;
            r[3] += 0.2f * kick;
            l[3] += 0.12f * kick;
        }
        r[1] += 0.05f * jitter;
        l[1] += 0.05f * jitter;

        // A long gun is held side-on, which brings the other shoulder up to the fore-end. Walking barely moves it.
        float stride = 0.3f * bodyY * (1 - aim);
        float twist = heavy ? -0.55f : pistol ? -0.05f * aim + stride : -0.45f + stride;
        if (single) twist = 0.5f * aim + bodyY * (1 - aim);
        twist += 0.3f * s.stab - (pistol ? 0.03f : 0.09f) * kick + 0.02f * jitter;
        for (int i = 0; i < 4; i++) {
            right[i] = r[i];
            left[i] = l[i];
        }
        // The arms hang from the torso, so take its lean and twist back out.
        right[0] -= bodyX;
        left[0] -= bodyX;
        right[1] -= twist;
        left[1] -= twist;
        return twist;
    }

    /** Both hands come to the gun and the left one runs through this gun's own sequence. */
    private static void reload(State s, float[] r, float[] l) {
        boolean pistol = s.gun == 2;
        float w = s.reload;
        // Gun turned in toward the chest where both hands can work on it.
        float[] grip = pistol ? new float[] {0.6f, 0.45f, -0.1f, 1.25f} : new float[] {0.45f, 0.45f, -0.15f, 1.15f};
        if (s.gun != 3) blend(r, w, grip[0], grip[1], grip[2], grip[3]);
        float[] hand = Reloads.leftHand(s.style, s.reloadProgress, s.reloadTime);
        blend(l, w, hand[0], hand[1], hand[2], hand[3]);
    }

    private static float[] mix(float[] a, float[] b, float t) {
        float[] out = new float[4];
        for (int i = 0; i < 4; i++) out[i] = lerp(t, a[i], b[i]);
        return out;
    }

    private static void blend(float[] arm, float t, float pitch, float yaw, float roll, float elbow) {
        arm[0] = lerp(t, arm[0], pitch);
        arm[1] = lerp(t, arm[1], yaw);
        arm[2] = lerp(t, arm[2], roll);
        arm[3] = lerp(t, arm[3], elbow);
    }

    /** One-handed item poses. Angles are vanilla's; side is +1 for the right arm, -1 for the left. */
    private static void hold(State s, Hold hold, float[] arm, int side, float bodyX, float bodyY) {
        float x = -(arm[0] + bodyX), y, elbow = 0;
        float headX = -s.headPitch, headY = -wrap(s.headYaw);
        switch (hold) {
            case ITEM -> { x = x * 0.5f - PI / 10; y = 0; elbow = 0.15f; }
            case BLOCK -> { x = x * 0.5f - 0.94f; y = -side * PI / 6; }
            case SPEAR -> { x = x * 0.5f - PI; y = 0; }
            case BRUSH -> { x = x * 0.5f - PI / 5; y = 0; }
            case HORN -> { x = clamp(headX, -1.2f, 1.2f) - 1.48f; y = headY - side * PI / 6; }
            case SPYGLASS -> { x = clamp(headX - 1.92f - 0.26f * s.crouch, -2.4f, 3.3f); y = headY - side * 0.26f; }
            case EAT -> {
                // Hand to mouth, with a small chewing movement.
                arm[0] = 1.1f - bodyX;
                arm[1] = side * 0.75f;
                arm[2] = 0;
                arm[3] = 1.0f + sin(s.age * 1.7f) * 0.1f;
                return;
            }
            default -> { return; }
        }
        arm[0] = -x - bodyX;
        arm[1] = -y - bodyY;
        arm[2] *= 0.3f;
        arm[3] = elbow;
    }

    /** Bows and crossbows move both arms. */
    private static void twoHanded(State s, float[] right, float[] left, float bodyX, float bodyY) {
        boolean main = s.right == Hold.BOW || s.right == Hold.CROSSBOW_CHARGE || s.right == Hold.CROSSBOW_HOLD;
        Hold hold = main ? s.right : s.left;
        float headX = -s.headPitch, headY = -wrap(s.headYaw);
        float rightX, rightY, leftX, leftY;
        if (hold == Hold.BOW) {
            rightX = leftX = -PI / 2 + headX;
            rightY = -0.1f + headY - (main ? 0 : 0.4f);
            leftY = 0.1f + headY + (main ? 0.4f : 0);
        } else if (hold == Hold.CROSSBOW_HOLD) {
            float primaryX = -PI / 2 + headX + 0.1f, otherX = -1.5f + headX;
            float primaryY = (main ? -0.3f : 0.3f) + headY, otherY = (main ? 0.6f : -0.6f) + headY;
            rightX = main ? primaryX : otherX;
            leftX = main ? otherX : primaryX;
            rightY = main ? primaryY : otherY;
            leftY = main ? otherY : primaryY;
        } else if (hold == Hold.CROSSBOW_CHARGE) {
            float primaryX = -0.97f, otherX = lerp(s.charge, -0.97f, -PI / 2);
            float primaryY = main ? -0.8f : 0.8f, otherY = lerp(s.charge, 0.4f, 0.85f) * (main ? 1 : -1);
            rightX = main ? primaryX : otherX;
            leftX = main ? otherX : primaryX;
            rightY = main ? primaryY : otherY;
            leftY = main ? otherY : primaryY;
        } else {
            return;
        }
        right[0] = -rightX - bodyX;
        right[1] = -rightY - bodyY;
        left[0] = -leftX - bodyX;
        left[1] = -leftY - bodyY;
        right[2] = right[3] = left[2] = left[3] = 0;
    }

    /**
     * Height of the lowest corner of a foot, in pixels. The leg is two 6 pixel boxes, 4 deep;
     * the hip turns about its middle and the knee about its front face.
     */
    public static float footHeight(float thigh, float knee) {
        float lowest = Float.MAX_VALUE;
        for (int z = 0; z <= 4; z += 4) {
            float shinY = -6 * cos(-knee) - z * sin(-knee);
            float shinZ = -6 * sin(-knee) + z * cos(-knee);
            float y = 6 + shinY - 12, back = -2 + shinZ;
            lowest = Math.min(lowest, 12 + y * cos(thigh) - back * sin(thigh));
        }
        return lowest;
    }

    /** Extra hip angle (knee takes twice as much) that raises the foot by this many pixels. */
    private static float fold(float thigh, float knee, float raise) {
        if (raise <= 0.01f) return 0;
        float target = footHeight(thigh, knee) + raise;
        float low = 0, high = 1.3f;
        for (int i = 0; i < 16; i++) {
            float middle = (low + high) / 2;
            if (footHeight(thigh + middle, knee + 2 * middle) < target) low = middle;
            else high = middle;
        }
        return low;
    }

    /** Rows: time, arm pitch, yaw, roll, elbow, torso twist, torso lean. Right-handed. */
    private static float[][] keys(Swing swing) {
        return switch (swing) {
            case SLASH -> new float[][] {{0.22f, 2.3f, -0.55f, 0.55f, 0.9f, -0.45f, 0.05f},
                    {0.5f, 1.25f, 0.55f, 0.15f, 0.15f, 0.4f, -0.12f}, {0.7f, 0.65f, 0.9f, 0.05f, 0.35f, 0.5f, -0.1f}};
            case BACKHAND -> new float[][] {{0.22f, 1.5f, 1.15f, 0, 1.3f, 0.45f, 0},
                    {0.5f, 1.35f, 0.05f, 0.35f, 0.15f, -0.3f, -0.1f}, {0.7f, 1.15f, -0.65f, 0.65f, 0.2f, -0.45f, -0.08f}};
            case CHOP -> new float[][] {{0.28f, 2.9f, -0.15f, 0.25f, 1.1f, -0.15f, 0.18f},
                    {0.55f, 0.85f, 0.15f, 0.05f, 0.15f, 0.1f, -0.4f}, {0.72f, 0.6f, 0.15f, 0.05f, 0.3f, 0.08f, -0.38f}};
            case TILL -> new float[][] {{0.3f, 2.1f, 0.1f, 0.15f, 0.4f, -0.1f, 0.05f},
                    {0.52f, 1.15f, 0.15f, 0.05f, 0.1f, 0.05f, -0.35f}, {0.8f, 0.35f, 0.15f, 0.1f, 1.5f, 0.1f, -0.25f}};
            case THRUST -> new float[][] {{0.3f, 0.3f, 0.1f, 0.15f, 1.9f, -0.5f, 0.08f},
                    {0.55f, 1.5f, 0.15f, 0, 0.05f, 0.45f, -0.28f}, {0.72f, 1.45f, 0.15f, 0, 0.1f, 0.4f, -0.24f}};
            case THROW -> new float[][] {{0.2f, 2.9f, -0.2f, 0.3f, 1.1f, -0.45f, 0.12f},
                    {0.5f, 1.4f, 0.5f, 0.1f, 0.1f, 0.5f, -0.3f}, {0.75f, 0.5f, 0.8f, 0.1f, 0.2f, 0.4f, -0.2f}};
            case PICK -> new float[][] {{0.25f, 2.75f, -0.2f, 0.3f, 0.8f, -0.25f, 0.1f},
                    {0.55f, 0.75f, 0.2f, 0.05f, 0.25f, 0.2f, -0.25f}, {0.7f, 0.65f, 0.2f, 0.05f, 0.4f, 0.18f, -0.22f}};
            case DIG -> new float[][] {{0.22f, 0.35f, 0.1f, 0.1f, 1.5f, -0.15f, -0.05f},
                    {0.5f, 0.85f, 0.2f, 0, 0.1f, 0.12f, -0.35f}, {0.75f, 1.45f, 0.15f, 0.15f, 0.8f, 0, -0.05f}};
            default -> new float[][] {{0.18f, 0.35f, 0, 0.2f, 1.9f, -0.3f, 0},
                    {0.45f, 1.6f, 0.3f, 0, 0, 0.42f, -0.1f}, {0.65f, 1.4f, 0.3f, 0, 0.3f, 0.35f, -0.08f}};
        };
    }

    /**
     * First-person item motion for the right hand: {x, y, z} in blocks, then {pitch, yaw, roll} in degrees.
     * Zero at both ends, so it joins up with vanilla's resting hand.
     */
    public static float[] firstPerson(Swing swing, float t) {
        float[][] keys = switch (swing) {
            case SLASH -> new float[][] {{0.2f, 0, 0.22f, 0, 5, 0, -15},
                    {0.5f, -0.42f, 0.16f, -0.22f, -75, 30, -10}, {0.7f, -0.62f, -0.08f, -0.12f, -80, 35, 25}};
            case BACKHAND -> new float[][] {{0.2f, -0.45f, 0.1f, -0.05f, -20, 35, 40},
                    {0.5f, -0.2f, 0.12f, -0.22f, -65, 30, -10}, {0.7f, 0.08f, -0.02f, -0.08f, -55, 5, -45}};
            case CHOP -> new float[][] {{0.28f, -0.1f, 0.34f, 0, 25, 0, -5},
                    {0.55f, -0.25f, -0.05f, -0.25f, -80, 30, 0}, {0.72f, -0.25f, -0.15f, -0.2f, -70, 30, 0}};
            case PICK -> new float[][] {{0.25f, -0.06f, 0.26f, 0, 20, 0, -8},
                    {0.55f, -0.24f, 0, -0.22f, -70, 30, -5}, {0.7f, -0.24f, -0.08f, -0.18f, -60, 30, -5}};
            case TILL -> new float[][] {{0.3f, -0.1f, 0.2f, -0.1f, 10, 0, 0},
                    {0.52f, -0.25f, -0.05f, -0.4f, -70, 25, 0}, {0.8f, -0.15f, -0.2f, 0, -50, 20, 0}};
            case THRUST -> new float[][] {{0.3f, 0.05f, 0.05f, 0.25f, -20, 10, 0},
                    {0.55f, -0.3f, 0.12f, -0.55f, -65, 25, 0}, {0.72f, -0.3f, 0.1f, -0.5f, -60, 25, 0}};
            default -> new float[][] {{0.22f, -0.1f, 0.08f, 0.1f, 10, 0, 0},
                    {0.5f, -0.25f, 0, -0.3f, -60, 25, 0}, {0.75f, -0.2f, 0.18f, -0.1f, -15, 0, 20}};
        };
        float[] motion = new float[6];
        for (int i = 0; i < 6; i++) motion[i] = track(t, keys, i + 1, 0, 1, 0);
        return motion;
    }

    /** Eases through one column of the keys, starting and ending on the resting value. */
    private static float track(float t, float[][] keys, int column, float rest, float scale, float offset) {
        float fromTime = 0, from = rest;
        for (float[] key : keys) {
            float to = key[column] * scale + offset;
            if (t < key[0]) return lerp(smooth((t - fromTime) / (key[0] - fromTime)), from, to);
            fromTime = key[0];
            from = to;
        }
        return lerp(smooth((t - fromTime) / (1 - fromTime)), from, rest);
    }

    private static float smooth(float v) {
        v = clamp(v, 0, 1);
        return v * v * (3 - 2 * v);
    }

    private static void rotate(float[] bone, float x, float y, float z) {
        bone[0] = x;
        bone[1] = y;
        bone[2] = z;
    }

    private static float sin(float v) { return (float) Math.sin(v); }
    private static float cos(float v) { return (float) Math.cos(v); }
    private static float pos(float v) { return Math.max(0, v); }
    private static float lerp(float t, float a, float b) { return a + (b - a) * t; }
    private static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }
    private static float wrap(float v) { return (float) Math.IEEEremainder(v, Math.PI * 2); }

    private Poser() {}
}
