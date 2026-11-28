import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** java tools/SmokeSprites.java DoomerCore/src/main/resources [preview.png] */
public class SmokeSprites {
    static final int FRAMES = 8, SIZE = 32;

    public static void main(String[] args) throws Exception {
        File dir = new File(args[0], "assets/doomercore/textures/particle");
        // Preview composites every frame over a dim sky with the game's 0.1 alpha cutoff.
        var preview = new BufferedImage(SIZE * FRAMES, SIZE, BufferedImage.TYPE_INT_RGB);
        for (int frame = 0; frame < FRAMES; frame++) {
            var image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            double t = frame / (FRAMES - 1.0);
            double vertex = .60 * (1 - .55 * t);
            int visible = 0;
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                double px = (x + .5) / SIZE * 2 - 1, py = (y + .5) / SIZE * 2 - 1;
                double wx = px + (fbm(px * 2.2 + frame * .16, py * 2.2, 11) - .5) * .75;
                double wy = py + (fbm(px * 2.2, py * 2.2 - frame * .16, 23) - .5) * .75;
                double body = smooth(1.0, .15, Math.hypot(wx, wy));
                double noise = clamp((fbm(px * 3.4 + 5, py * 3.4 + frame * .24, 7) - .5) * 2.1 + .5);
                double density = body * (.62 + .62 * noise) - t * .50 * (1 - noise);
                double border = smooth(1.0, .78, Math.max(Math.abs(px), Math.abs(py)));
                int alpha = (int)Math.round(clamp(density * 1.2) * border * 235);
                int tone = (int)Math.round(clamp((228 + 18 * (.5 - py * .5) + 12 * noise) / 255) * 255);
                image.setRGB(x, y, alpha << 24 | tone << 16 | tone << 8 | Math.min(255, tone + 3));
                double a = alpha / 255.0 * vertex;
                if (a < .1) a = 0; else visible++;
                preview.setRGB(frame * SIZE + x, y, blend(0x4c5966, tone, a));
            }
            ImageIO.write(image, "png", new File(dir, "cigarette_smoke_" + frame + ".png"));
            System.out.println("frame " + frame + " visible pixels " + visible);
        }
        if (args.length > 1) {
            var large = new BufferedImage(preview.getWidth() * 4, SIZE * 4, BufferedImage.TYPE_INT_RGB);
            var g = large.createGraphics();
            g.drawImage(preview, 0, 0, large.getWidth(), large.getHeight(), null);
            g.dispose();
            ImageIO.write(large, "png", new File(args[1]));
        }
    }

    static int blend(int under, int tone, double a) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8)
            out |= (int)Math.round((under >> shift & 255) * (1 - a) + tone * a) << shift;
        return out;
    }
    static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
    static double smooth(double zero, double one, double v) {
        double t = clamp((v - zero) / (one - zero));
        return t * t * (3 - 2 * t);
    }
    static double hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffff) / 65535.0;
    }
    static double value(double x, double y, int seed) {
        int ix = (int)Math.floor(x), iy = (int)Math.floor(y);
        double fx = smooth(0, 1, x - ix), fy = smooth(0, 1, y - iy);
        double top = hash(ix, iy, seed) * (1 - fx) + hash(ix + 1, iy, seed) * fx;
        double bottom = hash(ix, iy + 1, seed) * (1 - fx) + hash(ix + 1, iy + 1, seed) * fx;
        return top * (1 - fy) + bottom * fy;
    }
    static double fbm(double x, double y, int seed) {
        return .62 * value(x, y, seed) + .26 * value(x * 2.03, y * 2.03, seed + 1) + .12 * value(x * 4.01, y * 4.01, seed + 2);
    }
}
