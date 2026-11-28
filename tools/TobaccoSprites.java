import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** java tools/TobaccoSprites.java DoomerCore/src/main/resources [preview.png] */
public class TobaccoSprites {
    static BufferedImage image;

    public static void main(String[] args) throws Exception {
        File root = new File(args[0], "assets/doomercore/textures");
        var sheet = new BufferedImage(16 * 8, 16 * 3, BufferedImage.TYPE_INT_ARGB);
        var g = sheet.createGraphics();
        // Crop stages: broad leaves climbing a stalk, with pale pink blossom once ripe.
        for (int stage = 0; stage < 8; stage++) {
            image = blank();
            var random = new Random(31 + stage);
            int height = 3 + stage * 12 / 7;
            for (int stalk : new int[]{4, 11}) {
                for (int y = 0; y < height; y++) put(stalk, 15 - y, shade(0x4f7a2a, random, 8));
                for (int leaf = 0; leaf <= stage / 2 + 1; leaf++) {
                    int y = 15 - 1 - leaf * Math.max(1, (height - 2) / (stage / 2 + 2));
                    int side = (leaf + stalk) % 2 == 0 ? 1 : -1;
                    int length = 2 + Math.min(3, stage / 2);
                    int base = stage == 7 && leaf == 0 ? 0xa7a43c : stage < 3 ? 0x6da437 : 0x5c9332;
                    blade(stalk, y, side, length, base, random);
                    if (stage > 2) blade(stalk, y - 1, -side, length - 1, base, random);
                }
                if (stage == 7) for (int[] bloom : new int[][]{{0, 0}, {-1, 0}, {1, 1}, {0, -1}})
                    put(stalk + bloom[0], 15 - height + bloom[1], shade(0xd58aa4, random, 12));
            }
            save(root, "block/tobacco_stage" + stage);
            g.drawImage(image, stage * 16, 0, null);
        }
        // Hanging bundles cure from green through yellow and ochre to brown.
        int[][] cures = {{0x6f9f2e, 0x88b83c, 0x54781f}, {0x9fa636, 0xbdb544, 0x6f8a28}, {0xb98c2c, 0xa5622a, 0xc7a23a}, {0x7d4a21, 0x98602b, 0x5a3417}};
        for (int age = 0; age < 4; age++) {
            image = blank();
            var random = new Random(7);
            for (int leaf = 0; leaf < 8; leaf++) {
                int x = leaf * 2 + random.nextInt(2), length = 9 + random.nextInt(8);
                int colour = cures[age][random.nextInt(3)];
                for (int y = 0; y < Math.min(16, length); y++) {
                    int width = y < 2 ? 1 : y > length - 3 ? 1 : y > length - 6 ? 2 : 3;
                    int bend = (int)Math.round(Math.sin(y * .35 + leaf) * .8);
                    for (int w = 0; w < width; w++) put(x + bend + w - width / 2, y, shade(colour, random, 14));
                    if (y > 1 && y < length - 3) put(x + bend, y, shade(lighten(colour, 26), random, 6));
                }
            }
            for (int x = 0; x < 16; x++) { put(x, 0, shade(0x5b4526, random, 10)); if (x % 3 == 1) put(x, 1, shade(0x8c7142, random, 10)); }
            save(root, "block/drying_tobacco_" + age);
            g.drawImage(image, age * 16, 16, null);
        }
        var random = new Random(5);
        image = blank();
        for (int i = 0; i < 13; i++) {
            int y = 14 - i, x = 2 + i, width = (int)Math.round(Math.sin(Math.PI * (i + .5) / 13.5) * 3.4);
            for (int w = -width; w <= width; w++) put(x + (w + 1) / 2, y + w / 2, shade(w == 0 ? 0xa8c968 : 0x5f9531, random, 10));
        }
        put(1, 15, 0xff4c6b25);
        save(root, "item/green_tobacco_leaf");
        g.drawImage(image, 0, 32, null);
        image = blank();
        for (int[] seed : new int[][]{{4, 5}, {9, 4}, {6, 9}, {11, 8}, {3, 11}, {9, 12}, {12, 12}}) {
            put(seed[0], seed[1], shade(0xb08a4e, random, 8));
            put(seed[0] + 1, seed[1], shade(0x7c5a2e, random, 8));
            put(seed[0], seed[1] + 1, shade(0x5e4220, random, 8));
        }
        save(root, "item/tobacco_seeds");
        g.drawImage(image, 16, 32, null);
        // The cured leaves as an item: three brown blades tied at the stem.
        image = blank();
        for (int blade = -1; blade <= 1; blade++)
            for (int i = 0; i < 11; i++) {
                int x = 8 + blade * (i * 5 / 10), y = 3 + i, width = i < 2 || i > 8 ? 1 : 2;
                for (int w = 0; w < width + 1; w++) put(x + w - 1, y + Math.abs(blade), shade(w == 1 ? 0xb27a3a : cures[3][blade + 1], random, 12));
            }
        for (int x = 6; x <= 10; x++) put(x, 3, 0xffcbb27a);
        put(8, 2, 0xff5a3417); put(8, 1, 0xff5a3417);
        save(root, "item/tobacco");
        g.drawImage(image, 32, 32, null);
        g.dispose();
        if (args.length > 1) {
            var large = new BufferedImage(sheet.getWidth() * 6, sheet.getHeight() * 6, BufferedImage.TYPE_INT_RGB);
            var graphics = large.createGraphics();
            graphics.setColor(new java.awt.Color(0x8fa7c4));
            graphics.fillRect(0, 0, large.getWidth(), large.getHeight());
            graphics.drawImage(sheet, 0, 0, large.getWidth(), large.getHeight(), null);
            graphics.dispose();
            ImageIO.write(large, "png", new File(args[1]));
        }
    }

    static BufferedImage blank() { return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB); }
    static void blade(int x, int y, int side, int length, int colour, Random random) {
        for (int i = 1; i <= length; i++) {
            int rise = i < length ? -(i / 3) : -(i / 3) + 1;
            put(x + side * i, y + rise, shade(colour, random, 10));
            if (i < length) put(x + side * i, y + rise - 1, shade(lighten(colour, 18), random, 8));
        }
    }
    static void put(int x, int y, int argb) { if (x >= 0 && x < 16 && y >= 0 && y < 16) image.setRGB(x, y, argb); }
    static int lighten(int rgb, int by) { return Math.min(255, (rgb >> 16 & 255) + by) << 16 | Math.min(255, (rgb >> 8 & 255) + by) << 8 | Math.min(255, (rgb & 255) + by / 2); }
    static int shade(int rgb, Random random, int amount) {
        int d = random.nextInt(amount * 2 + 1) - amount;
        return 0xff000000 | clamp((rgb >> 16 & 255) + d) << 16 | clamp((rgb >> 8 & 255) + d) << 8 | clamp((rgb & 255) + d);
    }
    static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    static void save(File root, String name) throws Exception { ImageIO.write(image, "png", new File(root, name + ".png")); }
}
