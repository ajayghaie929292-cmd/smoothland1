package dev.stride;

/**
 * Turns on/off movement keys into a push that takes time to build up, stop and turn.
 * Pure math, no Minecraft classes.
 */
public final class Momentum {
    /** Change per game tick, where 1 is the full push of a movement key. */
    private static final float START = 0.12f, STOP = 0.17f, BRAKE = 0.24f, TURN = 0.32f;

    public float x, z;

    /** Moves one tick towards what the keys ask for. */
    public void step(float wantX, float wantZ) {
        float want = (float) Math.hypot(wantX, wantZ), have = (float) Math.hypot(x, z);
        double wanted = Math.atan2(wantZ, wantX);
        double heading = have > 0.05f ? Math.atan2(z, x) : wanted;
        if (want < 0.01f) {
            have = Math.max(0, have - STOP);
        } else {
            double turn = Math.IEEEremainder(wanted - heading, Math.PI * 2);
            if (Math.abs(turn) > 2.4) {
                // Asked to go back the way we came: plant the feet and brake first.
                have = Math.max(0, have - BRAKE);
            } else {
                heading += Math.max(-TURN, Math.min(TURN, turn));
                have = have < want ? Math.min(want, have + START) : Math.max(want, have - STOP);
            }
        }
        x = (float) (Math.cos(heading) * have);
        z = (float) (Math.sin(heading) * have);
    }
}
