package dev.smoothland;

/** Pure math (no Minecraft classes): heights of the four top corners of a terrain block. */
public final class Shape {
    public static final int OPEN = 0, NATURAL = 1, SOLID = 2;

    public interface Cells { int kind(int x, int y, int z); }

    /** A natural block with open space above it. */
    public static boolean isSurface(Cells c, int x, int y, int z) {
        return c.kind(x, y, z) == NATURAL && c.kind(x, y + 1, z) == OPEN;
    }

    /** Height of the grid corner (cx, cz), relative to the bottom of layer y. Shared by all 4 touching blocks. */
    public static float corner(Cells c, int cx, int y, int cz) {
        int open = 0;
        boolean wall = false;
        for (int x = cx - 1; x <= cx; x++) {
            for (int z = cz - 1; z <= cz; z++) {
                if (c.kind(x, y, z) == OPEN) { open++; continue; }
                if (c.kind(x, y + 1, z) != OPEN) {
                    if (isSurface(c, x, y + 1, z)) return 1.5f; // ramp up to a one-block step
                    wall = true;
                }
            }
        }
        return wall || open == 0 ? 1f : 0.5f;
    }

    /** Order: [x0z0, x1z0, x0z1, x1z1]. */
    public static float[] corners(Cells c, int x, int y, int z) {
        return new float[] { corner(c, x, y, z), corner(c, x + 1, y, z),
                             corner(c, x, y, z + 1), corner(c, x + 1, y, z + 1) };
    }

    public static float heightAt(float[] h, float fx, float fz) {
        float a = h[0] + (h[1] - h[0]) * fx;
        float b = h[2] + (h[3] - h[2]) * fx;
        return a + (b - a) * fz;
    }

    private Shape() {}
}
