import dev.smoothland.Shape;
import java.util.Random;

public class ShapeTest {
    public static void main(String[] args) {
        Random r = new Random(1);
        int checked = 0, steps = 0, gaps = 0;
        for (int run = 0; run < 2000; run++) {
            int[][] top = new int[12][12];
            for (int x = 0; x < 12; x++)
                for (int z = 0; z < 12; z++) top[x][z] = (x + z) / 4 + (run % 2 == 0 ? 0 : r.nextInt(2));
            Shape.Cells c = (x, y, z) ->
                    y <= top[Math.floorMod(x, 12)][Math.floorMod(z, 12)] ? Shape.NATURAL : Shape.OPEN;
            for (int x = 1; x < 10; x++)
                for (int z = 1; z < 10; z++) {
                    float[] a = Shape.corners(c, x, top[x][z], z);
                    float[] b = Shape.corners(c, x + 1, top[x + 1][z], z);
                    checked++;
                    float g = Math.max(Math.abs(top[x][z] + a[1] - top[x + 1][z] - b[0]),
                                       Math.abs(top[x][z] + a[3] - top[x + 1][z] - b[2]));
                    if (g > 0.001f) { if (run % 2 == 0) gaps++; else steps++; }
                }
        }
        System.out.println("edges=" + checked + " gapsOnGentleSlopes=" + gaps + " ledgesOnRoughGround=" + steps);
        if (gaps > 0) throw new AssertionError("gentle slopes should be seamless");
    }
}
