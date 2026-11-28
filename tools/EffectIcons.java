import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** java tools/EffectIcons.java src/main/resources [preview.png] */
public class EffectIcons {
    static BufferedImage image;

    public static void main(String[] args) throws Exception {
        File root = new File(args[0], "assets/doomercore/textures/mob_effect");
        String[] names = {"buzzed", "tipsy", "drunk", "wasted", "legless", "hangover"};
        var sheet = new BufferedImage(18 * names.length, 18, BufferedImage.TYPE_INT_ARGB);
        var g = sheet.createGraphics();
        // A beer mug that leans further the drunker it gets, with one pip per stage.
        double[] lean = {0, 7, 16, 28, 44};
        for (int stage = 0; stage < 5; stage++) {
            image = new BufferedImage(18, 18, BufferedImage.TYPE_INT_ARGB);
            double angle = Math.toRadians(lean[stage]), cos = Math.cos(angle), sin = Math.sin(angle);
            for (int y = 0; y < 18; y++) for (int x = 0; x < 18; x++) {
                double dx = x - 8.5, dy = y - 7.5, u = dx * cos + dy * sin + 8, v = -dx * sin + dy * cos + 7.5;
                int colour = mug((int)Math.floor(u), (int)Math.floor(v));
                if (colour != 0) image.setRGB(x, y, colour);
            }
            for (int pip = 0; pip <= stage; pip++) {
                image.setRGB(2 + pip * 3, 16, 0xfff2c14e);
                image.setRGB(3 + pip * 3, 16, 0xffb57a1e);
            }
            ImageIO.write(image, "png", new File(root, names[stage] + ".png"));
            g.drawImage(image, stage * 18, 0, null);
        }
        // Hangover: a dull spinning headache.
        image = new BufferedImage(18, 18, BufferedImage.TYPE_INT_ARGB);
        for (double t = 0; t < 4.6 * Math.PI; t += .04) {
            double r = .5 + t * .5;
            int x = (int)Math.round(8.5 + Math.cos(t) * r), y = (int)Math.round(8.5 + Math.sin(t) * r);
            if (x >= 0 && x < 18 && y >= 0 && y < 18) image.setRGB(x, y, t < 7 ? 0xffd2d68c : 0xff8a8f5a);
        }
        for (int[] spark : new int[][]{{2, 2}, {15, 3}, {3, 15}}) {
            for (int[] arm : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                image.setRGB(spark[0] + arm[0], spark[1] + arm[1], 0xffe8e6c8);
        }
        ImageIO.write(image, "png", new File(root, "hangover.png"));
        g.drawImage(image, 90, 0, null);
        g.dispose();
        if (args.length > 1) {
            var large = new BufferedImage(sheet.getWidth() * 8, sheet.getHeight() * 8, BufferedImage.TYPE_INT_RGB);
            var graphics = large.createGraphics();
            graphics.setColor(new java.awt.Color(0x3c3c3c));
            graphics.fillRect(0, 0, large.getWidth(), large.getHeight());
            graphics.drawImage(sheet, 0, 0, large.getWidth(), large.getHeight(), null);
            graphics.dispose();
            ImageIO.write(large, "png", new File(args[1]));
        }
    }

    static int mug(int x, int y) {
        if (y >= 2 && y <= 4 && x >= 3 && x <= 11) return y == 2 && (x == 3 || x == 11 || x == 7) ? 0 : y == 4 ? 0xffd9d3bd : 0xfff6f1dd;
        if (y >= 5 && y <= 13 && x >= 4 && x <= 10) return x == 4 || x == 10 || y == 13 ? 0xff7a4f14 : x == 5 ? 0xfff4c552 : x == 9 ? 0xffb0741c : 0xffdd9a2a;
        if (x >= 11 && x <= 13 && y >= 6 && y <= 11) return x == 13 || y == 6 || y == 11 ? 0xffcfc9b4 : 0;
        return 0;
    }
}
