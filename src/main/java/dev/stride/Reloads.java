package dev.stride;

/**
 * How each gun is reloaded and worked. Every sequence has three tracks over the reload (0 to 1):
 * where the left hand goes, how the gun tips, and how far the right hand leaves the grip.
 * Pure maths, shared by the body pose and the gun's angle so they stay in step.
 */
public final class Reloads {
    public enum Style {
        AR, AK, HK, BULLPUP, TOP_MAG, GRIP_MAG, PISTOL, REVOLVER, TUBE, LEVER, BREAK, BELT,
        BOLT_SNIPER, CLIP_BOLT, HEAVY_SNIPER, ROCKET, LAUNCHER
    }

    /** TaCZ's own guns by name; add-on guns fall back to their type. */
    public static Style style(String id, String type) {
        return switch (id.substring(id.indexOf(':') + 1)) {
            case "ak47", "ak74m", "ak12", "rpk", "type_81", "svd", "sks_tactical", "qbz_191" -> Style.AK;
            case "hk_mp5a5", "hk_g3", "hk_mp7a1", "ump45" -> Style.HK;
            case "aug", "qbz_95" -> Style.BULLPUP;
            case "p90", "fn_evolys" -> Style.TOP_MAG;
            case "uzi" -> Style.GRIP_MAG;
            case "rhino357", "taurus500", "taurus943" -> Style.REVOLVER;
            case "m870", "m1014", "m1897", "spas_12" -> Style.TUBE;
            case "m1866" -> Style.LEVER;
            case "db_long", "db_short" -> Style.BREAK;
            case "aa12" -> Style.AK;
            case "m249", "pkm", "minigun" -> Style.BELT;
            case "ai_awp", "m700", "mrad" -> Style.BOLT_SNIPER;
            case "kar98", "springfield1873" -> Style.CLIP_BOLT;
            case "m95", "m107", "hm50b" -> Style.HEAVY_SNIPER;
            case "rpg7" -> Style.ROCKET;
            case "m320" -> Style.LAUNCHER;
            default -> switch (type) {
                case "pistol" -> Style.PISTOL;
                case "shotgun" -> Style.TUBE;
                case "sniper" -> Style.BOLT_SNIPER;
                case "mg" -> Style.BELT;
                case "rpg" -> Style.ROCKET;
                default -> Style.AR;
            };
        };
    }

    // Left hand places, as {pitch, yaw, roll, elbow}.
    private static final float[] PORT = {0.75f, -0.75f, 0, 0.75f}, PISTOL_PORT = {0.6f, -0.65f, 0, 1.0f},
            REAR = {0.45f, -0.5f, 0, 1.6f}, TOP = {1.35f, -0.7f, 0, 0.95f}, BELT = {-0.15f, 0.15f, -0.1f, 1.15f},
            PULL = {0.3f, -0.45f, 0, 0.35f}, SLAP = {1.0f, -0.75f, 0, 0.45f}, CHARGE = {1.15f, -0.55f, 0, 1.1f},
            BACK = {0.8f, -0.35f, 0.15f, 1.9f}, HIGH = {1.75f, -0.45f, 0.1f, 1.0f}, FORE = {0.95f, -0.75f, 0, 0.5f},
            MUZZLE = {1.5f, -0.5f, 0, 0.15f}, WIDE = {0.5f, 0.2f, -0.3f, 0.6f};

    private record Key(float at, float[] value) {}

    private static Key k(float at, float... value) {
        return new Key(at, value);
    }

    private static Key h(float at, float[] place) {
        return new Key(at, place);
    }

    private static float cycle(float time) {
        return 0.5f - 0.5f * (float) Math.cos(time * 10);
    }

    private static boolean loops(Style s) {
        return s == Style.TUBE || s == Style.LEVER;
    }

    /** Where the left hand is. */
    public static float[] leftHand(Style style, float p, float time) {
        if (loops(style)) {
            // One round after another: pouch, loading port, pouch.
            return sample(cycle(time), h(0, BELT), h(0.75f, style == Style.LEVER ? PISTOL_PORT : PORT), h(1, PORT));
        }
        return switch (style) {
            case AK -> sample(p, h(0, PORT), h(0.12f, PORT), h(0.22f, PULL), h(0.34f, BELT), h(0.46f, BELT),
                    h(0.62f, SLAP), h(0.68f, PORT), h(0.78f, CHARGE), h(0.88f, BACK), h(1, FORE));
            case HK -> sample(p, h(0, CHARGE), h(0.1f, BACK), h(0.18f, HIGH), h(0.28f, PORT), h(0.38f, PULL),
                    h(0.5f, BELT), h(0.66f, PORT), h(0.76f, CHARGE), h(0.86f, HIGH), h(0.91f, CHARGE), h(1, FORE));
            case BULLPUP -> sample(p, h(0, REAR), h(0.15f, REAR), h(0.3f, PULL), h(0.45f, BELT), h(0.62f, REAR),
                    h(0.72f, REAR), h(0.82f, CHARGE), h(0.9f, BACK), h(1, FORE));
            case TOP_MAG -> sample(p, h(0, TOP), h(0.15f, TOP), h(0.28f, HIGH), h(0.44f, BELT), h(0.62f, HIGH),
                    h(0.72f, TOP), h(0.82f, CHARGE), h(0.9f, BACK), h(1, FORE));
            case GRIP_MAG -> sample(p, h(0, REAR), h(0.2f, PULL), h(0.42f, BELT), h(0.62f, REAR), h(0.72f, REAR),
                    h(0.82f, TOP), h(0.9f, BACK), h(1, FORE));
            case PISTOL -> sample(p, h(0, PISTOL_PORT), h(0.2f, PULL), h(0.4f, BELT), h(0.6f, PISTOL_PORT),
                    h(0.68f, PISTOL_PORT), h(0.8f, CHARGE), h(0.9f, BACK), h(1, PISTOL_PORT));
            case REVOLVER -> sample(p, h(0, PISTOL_PORT), h(0.15f, TOP), h(0.24f, PISTOL_PORT), h(0.4f, BELT),
                    h(0.58f, PISTOL_PORT), h(0.66f, TOP), h(0.72f, PISTOL_PORT), h(0.84f, TOP), h(1, PISTOL_PORT));
            case BREAK -> sample(p, h(0, TOP), h(0.15f, FORE), h(0.3f, BELT), h(0.5f, TOP), h(0.6f, TOP),
                    h(0.68f, BELT), h(0.78f, TOP), h(0.9f, FORE), h(1, FORE));
            case BELT -> sample(p, h(0, TOP), h(0.14f, HIGH), h(0.24f, PORT), h(0.34f, PULL), h(0.46f, BELT),
                    h(0.6f, PORT), h(0.68f, TOP), h(0.76f, HIGH), h(0.82f, TOP), h(0.9f, CHARGE), h(0.95f, BACK),
                    h(1, FORE));
            case BOLT_SNIPER -> sample(p, h(0, FORE), h(0.08f, PORT), h(0.2f, PULL), h(0.34f, BELT),
                    h(0.5f, BELT), h(0.62f, PORT), h(0.68f, SLAP), h(0.76f, FORE), h(1, FORE));
            case CLIP_BOLT -> sample(p, h(0, FORE), h(0.2f, FORE), h(0.32f, BELT), h(0.46f, TOP), h(0.52f, PORT),
                    h(0.57f, TOP), h(0.62f, PORT), h(0.67f, TOP), h(0.76f, FORE), h(1, FORE));
            case HEAVY_SNIPER -> sample(p, h(0, FORE), h(0.1f, PORT), h(0.24f, PULL), h(0.4f, WIDE),
                    h(0.5f, BELT), h(0.64f, PORT), h(0.7f, SLAP), h(0.76f, PORT), h(0.84f, CHARGE),
                    h(0.92f, BACK), h(1, FORE));
            case ROCKET -> sample(p, h(0, FORE), h(0.15f, BELT), h(0.35f, BELT), h(0.55f, MUZZLE),
                    h(0.7f, CHARGE), h(0.8f, MUZZLE), h(0.9f, TOP), h(1, FORE));
            case LAUNCHER -> sample(p, h(0, TOP), h(0.15f, FORE), h(0.25f, PULL), h(0.45f, BELT), h(0.65f, TOP),
                    h(0.75f, PORT), h(0.86f, FORE), h(1, FORE));
            default -> sample(p, h(0, PORT), h(0.14f, PORT), h(0.26f, PULL), h(0.4f, BELT), h(0.5f, BELT),
                    h(0.66f, PORT), h(0.74f, SLAP), h(0.84f, TOP), h(0.9f, CHARGE), h(1, FORE));
        };
    }

    /** How the gun tips, as {muzzle up, turned left, underside rolled left} in radians. */
    public static float[] gun(Style style, float p, float time) {
        if (loops(style)) {
            float c = cycle(time);
            return style == Style.LEVER ? new float[] {-0.2f, 0.5f, 0.5f + 0.06f * c}
                    : new float[] {0.15f + 0.08f * c, 0.15f, -0.9f};
        }
        Key rest = k(0, 0, 0, 0), end = k(1, 0, 0, 0);
        return switch (style) {
            case AK -> sample(p, rest, k(0.12f, 0.25f, 0.3f, -0.4f), k(0.22f, 0.45f, 0.35f, -0.75f),
                    k(0.62f, 0.3f, 0.35f, -0.6f), k(0.68f, 0.45f, 0.35f, -0.45f), k(0.8f, 0.1f, 0.2f, 0.7f),
                    k(0.9f, 0.2f, 0.2f, 0.75f), end);
            case HK -> sample(p, rest, k(0.1f, 0.05f, 0.4f, 0.55f), k(0.24f, 0.25f, 0.4f, -0.5f),
                    k(0.66f, 0.3f, 0.4f, -0.5f), k(0.78f, 0.1f, 0.4f, 0.5f), k(0.88f, 0.15f, 0.4f, 0.5f),
                    k(0.92f, -0.12f, 0.3f, 0.2f), end);
            case BULLPUP -> sample(p, rest, k(0.15f, 0.75f, 0.5f, -0.35f), k(0.72f, 0.65f, 0.5f, -0.35f),
                    k(0.86f, 0.1f, 0.25f, 0.55f), end);
            case TOP_MAG -> sample(p, rest, k(0.15f, -0.25f, 0.6f, 0.45f), k(0.72f, -0.2f, 0.6f, 0.45f),
                    k(0.86f, 0.1f, 0.3f, -0.4f), end);
            case GRIP_MAG -> sample(p, rest, k(0.18f, 0.6f, 0.3f, -0.5f), k(0.72f, 0.55f, 0.3f, -0.5f),
                    k(0.88f, 0, 0.1f, 0.3f), end);
            case PISTOL -> sample(p, rest, k(0.12f, 0.8f, 0.45f, -0.8f), k(0.24f, 0.55f, 0.45f, -0.55f),
                    k(0.64f, 0.5f, 0.45f, -0.55f), k(0.7f, 0.75f, 0.45f, -0.55f), k(0.84f, 0.1f, 0.15f, 0.35f), end);
            case REVOLVER -> sample(p, rest, k(0.14f, 0.1f, 0.6f, -1.2f), k(0.24f, 1.4f, 0.5f, -0.9f),
                    k(0.4f, -0.8f, 0.5f, -0.7f), k(0.66f, -0.75f, 0.5f, -0.7f), k(0.82f, 0.2f, 0.4f, -0.9f),
                    k(0.88f, 0.15f, 0.2f, 0.4f), end);
            case BREAK -> sample(p, rest, k(0.15f, -0.9f, 0.3f, 0), k(0.25f, -0.7f, 0.3f, -0.2f),
                    k(0.8f, -0.75f, 0.3f, -0.1f), k(0.9f, 0.25f, 0.1f, 0), end);
            case BELT -> sample(p, rest, k(0.14f, -0.15f, 0.25f, 0.35f), k(0.24f, 0.1f, 0.4f, -0.4f),
                    k(0.6f, 0.15f, 0.4f, -0.4f), k(0.7f, -0.2f, 0.2f, 0.2f), k(0.82f, -0.32f, 0.2f, 0.2f),
                    k(0.93f, 0.1f, 0.15f, 0.6f), end);
            case BOLT_SNIPER -> sample(p, rest, k(0.1f, 0.2f, 0.35f, -0.35f), k(0.22f, 0.3f, 0.4f, -0.55f),
                    k(0.68f, 0.3f, 0.4f, -0.5f), k(0.76f, 0.15f, 0.2f, 0.45f), k(0.94f, 0.12f, 0.2f, 0.45f), end);
            case CLIP_BOLT -> sample(p, rest, k(0.1f, 0.15f, 0.2f, 0.55f), k(0.3f, -0.15f, 0.35f, 0.25f),
                    k(0.67f, -0.12f, 0.35f, 0.25f), k(0.76f, 0.1f, 0.2f, 0.5f), k(0.94f, 0.08f, 0.2f, 0.5f), end);
            case HEAVY_SNIPER -> sample(p, rest, k(0.12f, 0.35f, 0.45f, -0.3f), k(0.26f, 0.15f, 0.5f, -0.7f),
                    k(0.66f, 0.2f, 0.5f, -0.65f), k(0.72f, 0.45f, 0.5f, -0.5f), k(0.86f, -0.1f, 0.3f, 0.75f),
                    k(0.93f, -0.18f, 0.3f, 0.8f), end);
            case ROCKET -> sample(p, rest, k(0.2f, -0.6f, 0.6f, 0), k(0.4f, -0.45f, 0.75f, 0),
                    k(0.8f, -0.4f, 0.75f, 0), k(0.9f, 0.1f, 0.2f, 0.25f), end);
            case LAUNCHER -> sample(p, rest, k(0.15f, -0.7f, 0.35f, -0.3f), k(0.75f, -0.65f, 0.35f, -0.3f),
                    k(0.85f, 0.25f, 0.1f, 0), end);
            default -> sample(p, rest, k(0.14f, 0.25f, 0.35f, -0.65f), k(0.66f, 0.3f, 0.35f, -0.65f),
                    k(0.74f, 0.45f, 0.35f, -0.55f), k(0.86f, 0.1f, 0.25f, 0.6f), k(0.92f, -0.05f, 0.15f, 0.3f), end);
        };
    }

    /**
     * How far the right hand leaves the grip, as {out, up, back} in pixels. The gun is held still against it.
     * {@code weight} and {@code p} are the reload's, {@code bolt} and {@code since} the action between shots.
     */
    public static float[] rightHand(Style style, float weight, float p, float bolt, float since) {
        float[] out = {0, 0, 0};
        if (weight > 0 && (style == Style.BOLT_SNIPER || style == Style.CLIP_BOLT)) {
            // Bolt open at the start, closed again at the end.
            float q = p < 0.5f ? p / 0.12f : (p - 0.76f) / 0.22f;
            if (q >= 0 && q <= 1) out = scale(workBolt(q), weight);
        }
        if (bolt > 0 && (style == Style.BOLT_SNIPER || style == Style.CLIP_BOLT)) {
            out = scale(workBolt(Math.min(1, since / 0.75f)), bolt);
        }
        return out;
    }

    /** Hand up to the knob, draw it back, push it home, return to the grip. */
    private static float[] workBolt(float q) {
        return sample(q, k(0, 0, 0, 0), k(0.2f, 1.2f, 2.4f, 0.5f), k(0.45f, 1.5f, 2.6f, 3.6f),
                k(0.7f, 1.2f, 2.4f, 0), k(0.82f, 0.8f, 1.2f, 0), k(1, 0, 0, 0));
    }

    private static float[] scale(float[] v, float by) {
        for (int i = 0; i < v.length; i++) v[i] *= by;
        return v;
    }

    private static float[] sample(float at, Key... keys) {
        int i = 0;
        while (i < keys.length - 2 && at > keys[i + 1].at) i++;
        float t = Math.max(0, Math.min(1, (at - keys[i].at) / (keys[i + 1].at - keys[i].at)));
        t = t * t * (3 - 2 * t);
        float[] from = keys[i].value, to = keys[i + 1].value, out = new float[from.length];
        for (int n = 0; n < out.length; n++) out[n] = from[n] + (to[n] - from[n]) * t;
        return out;
    }

    private Reloads() {}
}
