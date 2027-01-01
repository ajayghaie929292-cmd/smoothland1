package dev.stride;

/**
 * Keeps the off hand on the gun. Works out where the gun hand ended up and which way the gun points,
 * then solves the other arm to reach a spot along it, so walking or turning cannot pull them apart.
 * Model pixels: +y up, -z forward, +x right.
 */
final class SupportHand {
    /**
     * Rewrites the left arm and forearm. {@code turn} and {@code pitch} are the gun's direction relative
     * to the model; {@code far} is how far up the gun the hand would like to be.
     */
    static void reach(float[][] bones, float turn, float pitch, float far, float weight) {
        float[] body = bones[1];
        float[] grip = hand(body, bones[3], bones[4][0], new float[] {6, 12, -2}, new float[] {5, 22, 0}, 5);
        float[] way = {(float) (-Math.sin(turn) * Math.cos(pitch)), (float) Math.sin(pitch),
                (float) (-Math.cos(turn) * Math.cos(pitch))};
        float[] shoulder = around(body, new float[] {-5, 22, 0}, new float[] {0, 12, 2});
        // As far forward as the arm can stretch.
        float[] goal = new float[3];
        for (float along = far; ; along -= 0.5f) {
            goal[0] = grip[0] + way[0] * along - 1;
            goal[1] = grip[1] + way[1] * along - 0.5f;
            goal[2] = grip[2] + way[2] * along;
            if (along <= 0.5f || distance(goal, shoulder) < 9.5f) break;
        }

        float[] q = {1.2f, -0.7f, 0.6f};
        float[] arm = bones[5].clone();
        for (int step = 0; step < 24; step++) {
            float[] at = left(body, arm, q);
            float[] error = {goal[0] - at[0], goal[1] - at[1], goal[2] - at[2]};
            float[][] slope = new float[3][];
            for (int i = 0; i < 3; i++) {
                float[] nudged = q.clone();
                nudged[i] += 0.01f;
                float[] to = left(body, arm, nudged);
                slope[i] = new float[] {(to[0] - at[0]) / 0.01f, (to[1] - at[1]) / 0.01f, (to[2] - at[2]) / 0.01f};
            }
            // Damped least squares, so a straight arm doesn't flail.
            float[][] m = new float[3][4];
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) m[i][j] = dot(slope[i], slope[j]) + (i == j ? 6 : 0);
                m[i][3] = dot(slope[i], error);
            }
            for (int i = 0; i < 3; i++) {
                for (int k = 0; k < 3; k++) {
                    if (k == i) continue;
                    float f = m[k][i] / m[i][i];
                    for (int j = i; j < 4; j++) m[k][j] -= f * m[i][j];
                }
            }
            for (int i = 0; i < 3; i++) q[i] += Math.max(-0.4f, Math.min(0.4f, m[i][3] / m[i][i]));
            q[0] = Math.max(-0.5f, Math.min(3.0f, q[0]));
            q[1] = Math.max(-1.5f, Math.min(0.6f, q[1]));
            q[2] = Math.max(0, Math.min(2.2f, q[2]));
        }
        bones[5][0] += (q[0] - bones[5][0]) * weight;
        bones[5][1] += (q[1] - bones[5][1]) * weight;
        bones[5][2] *= 1 - weight;
        bones[6][0] += (q[2] - bones[6][0]) * weight;
    }

    private static float[] left(float[] body, float[] arm, float[] q) {
        float[] posed = {q[0], q[1], 0, arm[3], arm[4], arm[5]};
        return hand(body, posed, q[2], new float[] {-5, 12.5f, 0}, new float[] {-5, 22, 0}, -5);
    }

    /** Where a point on the forearm lands once elbow, shoulder and torso have turned. */
    private static float[] hand(float[] body, float[] arm, float elbow, float[] point, float[] shoulder, float x) {
        float[] p = around(new float[] {elbow, 0, 0, 0, 0, 0}, point, new float[] {x, 18, 2});
        p = around(arm, p, shoulder);
        return around(body, p, new float[] {0, 12, 2});
    }

    /** One bone: turn about its pivot (x, then y, then z) and shift. GeckoLib mirrors the x shift. */
    private static float[] around(float[] bone, float[] p, float[] pivot) {
        double x = p[0] - pivot[0], y = p[1] - pivot[1], z = p[2] - pivot[2];
        double c = Math.cos(bone[0]), s = Math.sin(bone[0]);
        double y1 = y * c - z * s, z1 = y * s + z * c;
        c = Math.cos(bone[1]);
        s = Math.sin(bone[1]);
        double x2 = x * c + z1 * s, z2 = -x * s + z1 * c;
        c = Math.cos(bone[2]);
        s = Math.sin(bone[2]);
        double x3 = x2 * c - y1 * s, y3 = x2 * s + y1 * c;
        return new float[] {(float) x3 + pivot[0] - bone[3], (float) y3 + pivot[1] + bone[4],
                (float) z2 + pivot[2] + bone[5]};
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float distance(float[] a, float[] b) {
        float[] d = {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
        return (float) Math.sqrt(dot(d, d));
    }

    private SupportHand() {}
}
