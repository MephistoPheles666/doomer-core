import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.*;
import java.io.File;
import java.util.*;

/**
 * Grades captured faces to the look of the original menu picture and stores them as palette PNGs.
 * java tools/PanoramaStyle.java DoomerCore/build/panorama/raw DoomerCore/src/main/resources
 *      DoomerCore/src/main/resources/assets/doomercore/textures/menu.png [contact-sheet.png]
 */
public class PanoramaStyle {
    static final int COLORS = 96;
    static final int[][] BAYER = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};

    public static void main(String[] args) throws Exception {
        File[] scenes = new File(args[0]).listFiles(f -> new File(f, "screenshots/panorama_5.png").isFile());
        Arrays.sort(scenes);
        int[] reference = histogram(ImageIO.read(new File(args[2])));
        double refMid = percentile(reference, .5), refHigh = percentile(reference, .96);
        System.out.printf("menu reference: median %.3f, highlights %.3f%n", refMid, refHigh);
        var sheet = args.length > 3 ? new BufferedImage(2 * 4 * 240, (scenes.length + 1) / 2 * 240, BufferedImage.TYPE_INT_RGB) : null;
        long total = 0;
        for (int s = 0; s < scenes.length; s++) {
            var faces = new BufferedImage[6];
            var ring = new int[256];
            for (int f = 0; f < 6; f++) {
                faces[f] = ImageIO.read(new File(scenes[s], "screenshots/panorama_" + f + ".png"));
                if (faces[f].getWidth() != faces[f].getHeight()) throw new IllegalStateException("Faces must be square");
                faces[f] = grade(faces[f]);
                if (f < 4) { int[] h = histogram(faces[f]); for (int i = 0; i < 256; i++) ring[i] += h[i]; }
            }
            // One curve for all six faces keeps the cube seamless. Each scene keeps part of its own mood.
            double mid = percentile(ring, .5), high = percentile(ring, .96);
            double wantMid = clamp(Math.sqrt(mid * refMid * 1.7), .125, .22);
            double gamma = clamp(Math.log(wantMid) / Math.log(clamp(mid, .02, .8)), .62, 1.3);
            // Lift dim highlights towards the reference, and never let snow glare past it.
            double lit = Math.pow(Math.max(.05, high), gamma);
            double gain = clamp(clamp(lit, refHigh * .68, refHigh * 1.12) / lit, .75, 1.45);
            int[] curve = new int[256];
            for (int i = 0; i < 256; i++) curve[i] = (int)Math.round(255 * clamp(Math.pow(i / 255.0, gamma) * gain, 0, 1));
            for (var face : faces) {
                var random = new Random(31L * s + face.getRGB(7, 7));
                for (int y = 0; y < face.getHeight(); y++) for (int x = 0; x < face.getWidth(); x++) {
                    int c = face.getRGB(x, y);
                    // Film grain in 2x2 clumps, like the compressed original.
                    if ((x & 1) == 0) random.nextInt();
                    int grain = (hash(x / 2, y / 2, s) % 7) - 3;
                    face.setRGB(x, y, rgb(curve[c >> 16 & 255] + grain, curve[c >> 8 & 255] + grain, curve[c & 255] + grain));
                }
            }
            IndexColorModel palette = palette(faces);
            int[] nearest = new int[1 << 15];
            Arrays.fill(nearest, -1);
            String id = String.format(Locale.ROOT, "%02d", Integer.parseInt(scenes[s].getName()));
            File out = new File(args[1], "assets/doomercore/textures/gui/panorama/" + id);
            out.mkdirs();
            for (int f = 0; f < 6; f++) {
                var indexed = quantize(faces[f], palette, nearest);
                File file = new File(out, "panorama_" + f + ".png");
                ImageIO.write(indexed, "png", file);
                total += file.length();
                if (sheet != null && f < 4) {
                    var g = sheet.createGraphics();
                    g.drawImage(indexed, (s % 2) * 960 + f * 240, s / 2 * 240, 240, 240, null);
                    if (f == 0) { g.setColor(Color.YELLOW); g.setFont(new Font("SansSerif", Font.BOLD, 18)); g.drawString(id, (s % 2) * 960 + 6, s / 2 * 240 + 22); }
                    g.setColor(Color.RED);
                    if (s % 2 == 1 && f == 0) g.fillRect(960, s / 2 * 240, 3, 240);
                    g.dispose();
                }
            }
            System.out.printf("%s gamma %.2f gain %.2f%n", id, gamma, gain);
        }
        if (sheet != null) ImageIO.write(sheet, "png", new File(args[3]));
        System.out.printf("%d panoramas, %.1f MB%n", scenes.length, total / 1048576.0);
    }

    /** The same colour grade as doomer.fsh, without its screen vignette (that would show cube seams). */
    static BufferedImage grade(BufferedImage in) {
        var out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_RGB);
        double[] tint = {.76, .80, .83}, lift = {.025, .030, .035};
        for (int y = 0; y < in.getHeight(); y++) for (int x = 0; x < in.getWidth(); x++) {
            int c = in.getRGB(x, y);
            double r = (c >> 16 & 255) / 255.0, g = (c >> 8 & 255) / 255.0, b = (c & 255) / 255.0;
            double l = .2126 * r + .7152 * g + .0722 * b;
            double[] v = {r, g, b};
            int[] o = new int[3];
            for (int i = 0; i < 3; i++) o[i] = (int)Math.round(255 * clamp(((l + (v[i] - l) * .12) * tint[i]) * .9 + lift[i], 0, 1));
            out.setRGB(x, y, rgb(o[0], o[1], o[2]));
        }
        return out;
    }

    static int[] histogram(BufferedImage image) {
        int[] h = new int[256];
        for (int y = 0; y < image.getHeight(); y += 2) for (int x = 0; x < image.getWidth(); x += 2) {
            int c = image.getRGB(x, y);
            h[(int)(.2126 * (c >> 16 & 255) + .7152 * (c >> 8 & 255) + .0722 * (c & 255))]++;
        }
        return h;
    }

    static double percentile(int[] histogram, double part) {
        long total = Arrays.stream(histogram).asLongStream().sum(), seen = 0;
        for (int i = 0; i < 256; i++) if ((seen += histogram[i]) >= total * part) return i / 255.0;
        return 1;
    }

    /** k-means over a sample of all six faces, so neighbouring faces share one palette. */
    static IndexColorModel palette(BufferedImage[] faces) {
        var random = new Random(7);
        int[] sample = new int[24000];
        for (int i = 0; i < sample.length; i++) {
            var face = faces[i % 6];
            sample[i] = face.getRGB(random.nextInt(face.getWidth()), random.nextInt(face.getHeight()));
        }
        int[] sorted = Arrays.stream(sample).boxed().sorted(Comparator.comparingInt(c -> (c >> 16 & 255) + (c >> 8 & 255) * 2 + (c & 255)))
                .mapToInt(Integer::intValue).toArray();
        double[][] centres = new double[COLORS][3];
        for (int k = 0; k < COLORS; k++) {
            // Half by population, half spread over the range so small bright lamps keep their own tones.
            int c = k % 2 == 0 ? sorted[(int)((k + .5) / COLORS * sorted.length)] : sorted[Math.min(sorted.length - 1, (int)(sorted.length * (.9 + .1 * k / COLORS)))];
            centres[k] = new double[]{c >> 16 & 255, c >> 8 & 255, c & 255};
        }
        for (int round = 0; round < 10; round++) {
            double[][] sum = new double[COLORS][4];
            for (int c : sample) {
                int best = closest(centres, c >> 16 & 255, c >> 8 & 255, c & 255);
                sum[best][0] += c >> 16 & 255; sum[best][1] += c >> 8 & 255; sum[best][2] += c & 255; sum[best][3]++;
            }
            for (int k = 0; k < COLORS; k++) if (sum[k][3] > 0)
                centres[k] = new double[]{sum[k][0] / sum[k][3], sum[k][1] / sum[k][3], sum[k][2] / sum[k][3]};
        }
        byte[] r = new byte[COLORS], g = new byte[COLORS], b = new byte[COLORS];
        for (int k = 0; k < COLORS; k++) { r[k] = (byte)Math.round(centres[k][0]); g[k] = (byte)Math.round(centres[k][1]); b[k] = (byte)Math.round(centres[k][2]); }
        return new IndexColorModel(8, COLORS, r, g, b);
    }

    static BufferedImage quantize(BufferedImage image, IndexColorModel palette, int[] cache) {
        double[][] centres = new double[COLORS][];
        for (int k = 0; k < COLORS; k++) centres[k] = new double[]{palette.getRed(k), palette.getGreen(k), palette.getBlue(k)};
        var out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_BYTE_INDEXED, palette);
        var raster = out.getRaster();
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            int c = image.getRGB(x, y), dither = (BAYER[y & 3][x & 3] - 8) / 4;
            int r = (int)clamp((c >> 16 & 255) + dither, 0, 255), g = (int)clamp((c >> 8 & 255) + dither, 0, 255), b = (int)clamp((c & 255) + dither, 0, 255);
            int key = (r >> 3) << 10 | (g >> 3) << 5 | b >> 3;
            if (cache[key] < 0) cache[key] = closest(centres, r, g, b);
            raster.setSample(x, y, 0, cache[key]);
        }
        return out;
    }

    static int closest(double[][] centres, int r, int g, int b) {
        int best = 0;
        double distance = Double.MAX_VALUE;
        for (int k = 0; k < centres.length; k++) {
            double dr = centres[k][0] - r, dg = centres[k][1] - g, db = centres[k][2] - b, d = dr * dr + dg * dg + db * db;
            if (d < distance) { distance = d; best = k; }
        }
        return best;
    }

    static int hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ h >>> 13) * 1274126177;
        return (h ^ h >>> 16) & 0x7fffffff;
    }
    static int rgb(int r, int g, int b) {
        return (int)clamp(r, 0, 255) << 16 | (int)clamp(g, 0, 255) << 8 | (int)clamp(b, 0, 255);
    }
    static double clamp(double v, double low, double high) { return Math.max(low, Math.min(high, v)); }
}
